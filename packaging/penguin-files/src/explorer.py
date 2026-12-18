# SPDX-License-Identifier: GPL-3.0-or-later
"""Session-only state for the Xfce file explorer. No background service or query logs."""
from __future__ import annotations

import errno
import os
import queue
import subprocess
import threading
import time
import unicodedata as ud
from dataclasses import dataclass

import catalog
import bundle
import terminal
import projects
from workspace import Workspace


@dataclass(frozen=True)
class Row:
    entry: catalog.Entry
    hint: str = ""
    number: int = 0


def amount(value):
    for unit in ("B","KiB","MiB","GiB","TiB"):
        if value < 1024 or unit == "TiB":
            if value >= 100 or unit == "B" or int(value) == value:
                return f"{value:.0f} {unit}"
            return (f"{value:.1f} {unit}").replace(".", ",")
        value /= 1024


def message(error):
    if isinstance(error, InterruptedError):
        return "Cancelado"
    if isinstance(error, (ValueError,)) and type(error) is ValueError and str(error):
        return str(error)[:160]
    if getattr(error, "errno", None) == errno.ENOSPC:
        return "Espacio insuficiente. Se reservan 64 MiB libres."
    return "No se pudo completar. Actualiza la lista y comprueba el archivo."


class Explorer:
    def __init__(self,home,initial=""):
        self.home = home
        self.closed = False
        self.dirty = True
        self.rows = []
        self.entries = []
        self.directories = []
        self.marked = {}
        self.mode = 0
        self.page = "list"
        self.partial = self.scan_partial = False
        self.queries = [""] * 4
        self.query_focus = False
        self.replace = False
        self.cursor = 0
        self.index = 0
        self.top = 0
        self.showing = self.list_showing = 5
        self.reveal_index = False
        self._size_rows = None
        self.detail_top = 0
        self.horizontal = 0
        self.body = []
        self.packed_path = ""
        self.subject = None
        self.line = 0
        self.hits = []
        self.hover = None
        self.drag = None
        self.zoom = 1.0
        self.step = 65
        self.match_position = 0
        self.verified = None
        self.action = None
        self.notification = ""
        self.expires = 0
        self.pending = None
        self.jobs = queue.SimpleQueue()
        self.thread = None
        self.cancel = None
        self.callback = None
        self.spinning = 0
        self.processes = []
        self.scope = ""
        self.desk = Workspace(self)
        self.initial = initial
        self.hidden = False
        self.install_path = ""
        self.reload()

    @property
    def query(self):
        return self.queries[self.mode]

    @property
    def busy(self):
        return self.callback is not None

    def note(self, text):
        self.notification = text
        self.expires = time.monotonic() + 4.5
        self.dirty = True

    def start(self, title, job, accept):
        if self.busy or self.closed:
            return
        if self.page == "list" and self.pending is not None:
            self.filter()
        self.action = title
        self.callback = accept
        self.cancel = threading.Event()
        stopped = self.cancel.is_set
        self.notification = ""
        self.pending = None
        self.dirty = True
        def run():
            try:
                self.jobs.put((True,job(stopped)))
            except Exception as error:
                self.jobs.put((False, message(error)))
        # Wait for cancellation on close, particularly for ZIP cleanup.
        self.thread = threading.Thread(target=run, daemon=False)
        self.thread.start()

    def visible_size(self):
        if self.rows is not self._size_rows:
            self._size_rows = self.rows
            self._size_value = amount(sum(row.entry.size for row in self.rows))
        return self._size_value

    def wait_ms(self):
        if self.busy:
            return 65
        deadlines = []
        now = time.monotonic()
        if self.pending is not None:
            deadlines.append(self.pending)
        if self.notification:
            deadlines.append(self.expires)
        if self.processes:
            deadlines.append(now + 2)
        return max(1, int((min(deadlines)-now)*1000)) if deadlines else None

    def tick(self):
        now = time.monotonic()
        if self.processes:
            waiting = []
            for child in self.processes:
                status = child.poll()
                if status is None:
                    waiting.append(child)
                elif status:
                    self.note("No se pudo abrir la aplicación de Xfce.")
            self.processes = waiting
        if self.notification and self.expires < now:
            self.notification = ""
            self.dirty = True
        if self.busy:
            frame = int(now*8)%12
            if frame != self.spinning:
                self.spinning = frame
                self.dirty = True
            try:
                ok, data = self.jobs.get_nowait()
            except queue.Empty:
                pass
            else:
                callback = self.callback
                if not ok:
                    self.cancel = None
                self.callback = None
                self.thread = None
                self.action = None
                self.dirty = True
                if ok:
                    event = self.cancel
                    callback(data)
                    if self.cancel is event:
                        self.cancel = None
                else:
                    self.note(data)
        if self.pending is not None and now >= self.pending and not self.busy:
            self.pending = None
            self.filter()
        changed, self.dirty = self.dirty, False
        return changed

    def close(self):
        self.closed = True
        if self.busy:
            self.cancel.set()

    def scan(self, stop):
        folders = []
        entries, partial = catalog.scan(self.home, stop, folders=folders)
        return entries, partial, sorted(folders, key=str.casefold), projects.pins(self.home)

    def adopt(self,result):
        self.entries, self.scan_partial, self.directories, self.desk.pins = result
        current = {e.path:e for e in self.entries}
        old_count = len(self.marked)
        self.marked = {p:e for p,e in self.marked.items() if current.get(p)==e}
        self._size_rows = None
        self.filter(explicit=False)
        return old_count != len(self.marked)

    def reload(self,feedback=""):
        if self.busy:
            return
        self.page = "list"
        self.drag = None
        self.query_focus = False
        def apply(result):
            removed = self.adopt(result)
            initial,self.initial = self.initial,""
            if initial == "--proyectos":
                self.desk.home()
            elif initial == "--versiones":
                self.desk.history()
            elif feedback:
                self.note(feedback)
            elif removed:
                self.note("Se desmarcaron los archivos que han cambiado.")
        self.start("Leyendo la carpeta personal",self.scan,apply)

    def filter(self, explicit=False):
        self.partial = self.scan_partial
        self.pending = None
        q = self.query.strip()
        self.index = self.top = 0
        self.rows = []
        self.dirty = True
        entries = self.entries
        if self.scope:
            prefix = self.scope + "/"
            entries = [e for e in entries if e.path.startswith(prefix)]
        if self.mode == 2:
            if q and explicit:
                def apply(result):
                    lines,partial = result
                    self.partial |= partial
                    self.rows = [Row(e,s,n) for e,n,s in lines]
                    if not lines:
                        self.note("No se encontraron coincidencias en los textos leídos.")
                self.query_focus = False
                self.start("Buscando en el texto",lambda stop:catalog.find_text(self.home,entries,q,stop),apply)
            return
        candidates = catalog.search(entries,q)
        if self.mode == 3:
            if explicit:
                def apply(result):
                    groups,partial = result
                    self.partial |= partial
                    self.rows = [Row(e,f"Grupo {i}  ·  {len(g)} copias") for i,g in enumerate(groups,1) for e in g]
                    if not groups:
                        self.note("Sin duplicados entre los archivos revisados.")
                self.query_focus = False
                self.start("Verificando archivos del mismo tamaño",lambda stop:catalog.duplicates(self.home,candidates,stop),apply)
            return
        if self.mode == 1:
            candidates.sort(key=lambda e:-e.size)
        self.rows = [Row(e) for e in candidates]

    def focus(self):
        self.query_focus = True
        self.cursor = len(self.query)
        self.replace = False
        self.dirty = True

    def change(self, value, cursor):
        self.queries[self.mode] = value[:200]
        self.cursor = min(len(self.query), max(0,cursor))
        self.replace = False
        self.query_focus = True
        self.pending = time.monotonic() + .12
        self.rows = []
        self.top = self.index = 0
        self.notification = ""
        self.dirty = True

    def can_paste(self):
        return not self.closed and not self.busy and not self.hidden and self.page in ("desk.new","hash","list")

    def paste(self, value):
        if not self.can_paste():
            return
        if self.page=="desk.new":
            self.desk.input(value)
            return
        if not self.busy and self.page == "hash":
            # Never display or save arbitrary clipboard text. Re-open the
            # original file before reporting a match with a pasted reference.
            reference = value.strip().lower()
            self.verified = None
            if len(reference) != 64 or any(c not in "0123456789abcdef" for c in reference):
                self.note("Pega solo los 64 dígitos de la huella SHA-256.")
                return
            item = self.subject
            def checked(actual):
                self.show("hash",actual)
                self.verified = actual == reference
            self.start("Comprobando archivo",lambda stop:catalog.digest(self.home,item,stop),checked)
            return
        if self.busy or self.page != "list":
            return
        value = "".join(c for c in value if ud.category(c) not in ("Cc","Cs","Cf","Zl","Zp"))
        if value:
            if not self.query_focus:
                self.focus()
            q,i = ("",0) if self.replace else (self.query,self.cursor)
            value = value[:200-len(q)]
            self.change(q[:i]+value+q[i:],i+len(value))

    def show(self,page,body=""):
        if self.page=="list" and self.pending is not None:
            self.filter()
        self.page = page
        self.hover = None
        self.hits.clear()
        self.dirty = True
        self.query_focus = False
        self.detail_top = self.horizontal = 0
        self.body = body.split("\n") if body else []
        self.verified = None
        self.notification = ""
        self.pending = None
        self.drag = None

    def back(self):
        self.show("list")
        self.reveal_index = True
        if self.rows:
            self.showing = self.list_showing
            self.navigate(self.index)
        self.subject = None

    def mark(self,item):
        if item.path in self.marked:
            del self.marked[item.path]
        elif len(self.marked)<4096:
            self.marked[item.path] = item
        else:
            self.note("La selección admite hasta 4096 archivos.")
        self.dirty = True

    def inspect(self):
        if self.page != "list" or not self.rows:
            return
        row = self.rows[self.index]
        self.subject = row.entry
        self.line = row.number
        self.show("detail")
        def read(stop):
            try:
                return bundle.context(self.home, row.entry, row.number, stop)
            except ValueError:
                return ("Vista previa disponible para archivos de texto UTF-8.\nPuedes localizar este archivo en Thunar o calcular su SHA-256.", 0)
        def apply(result):
            body, self.match_position = result
            self.show("detail", body)
            if self.match_position:
                self.detail_top = max(0,self.match_position-3)
        self.start("Cargando vista previa",read,apply)

    def spawn(self, args):
        if self.hidden or self.closed or (self.cancel is not None and self.cancel.is_set()):
            raise OSError(errno.ECANCELED, "Apertura cancelada")
        self.processes.append(subprocess.Popen(args,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,
                                               stderr=subprocess.DEVNULL,close_fds=True))

    def open_folder(self,folder,project):
        self.spawn(["/usr/bin/thunar",folder])
        if project:
            self.spawn(["/usr/bin/xfce4-terminal","--disable-server","--working-directory="+folder])
        self.note("Abriendo carpeta y terminal…" if project else "Abriendo carpeta en Thunar…")

    def launch(self,project):
        item = self.subject
        try:
            if catalog.resolve(self.home,item.path) != item:
                raise OSError()
            path = os.path.join(self.home,item.path)
            folder = os.path.dirname(path)
            self.open_folder(folder,project)
        except OSError:
            self.note("No se pudo abrir la carpeta. Actualiza la lista.")

    def action_for(self,name):
        if not name or self.closed:
            return
        self.dirty = True
        if self.hidden or name=="hide":
            if name=="unhide" or not self.hidden:
                self.hidden = not self.hidden
                self.drag = None
                self.hits.clear()
            return
        if self.busy:
            if name == "stop":
                self.cancel.set()
            return
        if name=="dismiss":
            self.notification=""
            return
        if name.startswith("desk."):
            self.desk.action(name[5:])
            return
        if self.page.startswith("desk."):
            return
        # Multiple input events can be waiting before X has repainted. Only
        # accept actions from this page, particularly when confirming a ZIP.
        if self.page != "list" and (name in {"find","erase","go","pack","compare","clear","guide"}
                                    or name.startswith(("select:", "file:", "mode:"))):
            return
        if name in {"locate","digest","project","mark"} and self.page not in ("detail","hash"):
            return
        if name=="install" and self.page!="guide":
            return
        if name == "back":
            self.back()
        elif name == "refresh":
            self.reload()
        elif name == "guide":
            self.show("guide")
        elif name == "install":
            def installed(path):
                self.install_path = path
                self.show("installed",path)
            self.start("Guardando comando local",lambda stop:terminal.install(self.home,stop),installed)
        elif name == "find":
            self.focus()
        elif name == "erase":
            self.change("",0)
            self.filter()
        elif name == "go":
            self.query_focus = False
            self.filter(True)
        elif name.startswith("mode:"):
            self.mode = int(name[5:])
            self.query_focus = False
            self.filter()
        elif name.startswith(("select:","file:")):
            i = int(name.split(":")[1])
            if not 0 <= i < len(self.rows):
                return
            self.index = i
            self.query_focus = False
            if name.startswith("select:"):
                self.mark(self.rows[i].entry)
            else:
                self.inspect()
        elif name in ("prev", "next") and self.page=="detail" and self.line and self.rows:
            self.index = (self.index + (1 if name=="next" else -1)) % len(self.rows)
            self.back()
            self.navigate(self.index)
            self.inspect()
        elif name == "mark":
            self.mark(self.subject)
        elif name == "clear":
            self.marked.clear()
        elif name == "locate" or name == "project":
            self.launch(name=="project")
        elif name == "digest":
            self.verified = None
            item = self.subject
            self.start("Calculando SHA-256",lambda stop:catalog.digest(self.home,item,stop),
                       lambda sha:self.show("hash",sha))
        elif name == "compare" and len(self.marked)==2:
            if self.pending is not None:
                self.filter()
            first,second = self.marked.values()
            self.start("Comparando textos",lambda stop:bundle.compare(self.home,first,second,stop),
                       lambda out:self.show("diff",out))
        elif name == "pack" and self.marked:
            self.show("confirm","\n".join(self.marked))
        elif name == "confirm" and self.page=="confirm" and self.marked:
            selection = list(self.marked.values())
            def packed(path):
                self.marked.clear()
                self.mode = 0
                self.queries[0] = ""
                self.scope = ""
                self.packed_path = path
                self.show("packed",path)
            self.start("Creando y comprobando ZIP",lambda stop:bundle.write_zip(self.home,selection,stop),packed)

    def scroll(self,delta):
        if self.hidden:
            return
        if self.page in ("desk.history","desk.home"):
            self.desk.scroll(delta)
            return
        limit = len(self.rows) if self.page=="list" else len(self.body)
        last = max(0,limit-self.showing)
        if self.page=="list":
            self.top = max(0,min(self.top+delta,last))
            self.index = max(self.top,min(self.index,self.top+self.showing-1))
        else:
            self.detail_top = max(0,min(self.detail_top+delta,last))
        self.dirty = True

    def navigate(self,target):
        self.query_focus = False
        self.index = min(max(0,len(self.rows)-1),max(0,target))
        self.top = max(0,min(max(0,len(self.rows)-self.showing),max(self.index-self.showing+1,min(self.top,self.index))))
        self.dirty = True

    def key(self,key,text,ctrl,shift):
        if key=="F8":
            self.action_for("unhide" if self.hidden else "hide")
            return
        if self.hidden:
            if key=="Return":
                self.action_for("unhide")
            return
        if self.busy:
            if key=="Escape":
                self.action_for("stop")
            return
        if self.page.startswith("desk."):
            self.desk.key(key,text,ctrl,shift)
            return
        k = key.lower()
        if self.page=="list" and ctrl and k in ("p","n","h","t"):
            self.action_for("desk."+{"p":"home","n":"new","h":"history","t":"launch"}[k])
            return
        if self.page in ("detail","hash") and ctrl and k in ("s","e","h"):
            self.action_for("desk."+{"s":"save","e":"edit","h":"history"}[k])
            return
        enter = key in ("Return","KP_Enter")
        if key=="Escape":
            if self.page=="packed":
                self.reload()
            elif self.page!="list":
                self.back()
            elif self.query_focus:
                self.query_focus = False
            elif self.query:
                self.action_for("erase")
                self.query_focus = False
            elif self.marked:
                self.marked.clear()
            else:
                self.close()
            self.dirty = True
            return
        if key=="F1":
            self.action_for("guide")
            return
        if self.page!="list":
            details = self.page in ("detail","hash")
            if key=="BackSpace" or (enter and self.page=="packed"):
                if self.page=="packed": self.reload()
                else: self.back()
            elif key in ("Up","Down","Page_Up","Page_Down","Prior","Next","Home","End"):
                self.scroll({"Up":-1,"Down":1,"Home":-100000,"End":100000,"Prior":-self.showing,
                             "Page_Up":-self.showing}.get(key,self.showing))
            elif key in ("Right","Left"):
                self.horizontal = max(0,min(max(map(len,self.body),default=0)-1,
                                            self.horizontal+(12 if key=="Right" else -12)))
                self.dirty = True
            elif self.page=="confirm" and enter:
                self.action_for("confirm")
            elif self.page=="guide" and ctrl and k=="i":
                self.action_for("install")
            elif key=="F3":
                self.action_for("prev" if shift else "next")
            elif details and key=="space":
                self.action_for("mark")
            elif details and ctrl and k=="t":
                self.action_for("project")
            elif details and k=="h":
                self.action_for("digest")
            elif details and enter:
                self.action_for("locate")
            return
        if key=="F5":
            self.reload()
        elif ctrl and k=="f":
            self.focus()
            self.replace = True
        elif ctrl and k in ("1","2","3","4"):
            self.action_for("mode:"+str(int(k)-1))
        elif ctrl and k=="a" and self.query_focus:
            self.replace = True
            self.dirty = True
        elif ctrl and k=="d":
            self.action_for("compare")
        elif ctrl and k=="b":
            self.action_for("pack")
        elif key=="Tab":
            if self.query_focus:
                self.query_focus=False
                self.dirty=True
            else:
                self.focus()
        elif enter and (self.query_focus or not self.rows):
            self.action_for("go")
        elif self.query_focus and key in ("BackSpace","Delete","Left","Right","Home","End"):
            i,q = self.cursor,self.query
            if key in ("BackSpace","Delete"):
                if self.replace:
                    self.change("",0)
                elif key=="BackSpace" and i:
                    self.change(q[:i-1]+q[i:],i-1)
                elif key=="Delete":
                    self.change(q[:i]+q[i+1:],i)
            else:
                self.replace=False
                self.cursor=min(len(q),max(0,{"Home":0,"End":len(q),"Left":i-1,"Right":i+1}[key]))
                self.dirty=True
        elif key in ("Up","Down","Home","End","Page_Up","Page_Down","Prior","Next"):
            self.navigate({"Up":self.index-1,"Down":self.index+1,"Home":0,"End":len(self.rows),
                           "Prior":self.index-self.showing,"Page_Up":self.index-self.showing}.get(key,self.index+self.showing))
        elif enter:
            self.inspect()
        elif key=="space" and not self.query_focus and self.rows:
            self.mark(self.rows[self.index].entry)
        elif not ctrl and text:
            self.paste(text)

    def target(self,x,y):
        return next((name for name,a,b,w,h in reversed(self.hits) if a<=x<a+w and b<=y<b+h),None)

    def pointer(self,event,x,y):
        x,y = x/self.zoom,y/self.zoom
        target = self.target(x,y)
        if event=="down":
            self.drag=(x,y,target,False)
        elif event=="move":
            if self.drag:
                ox,oy,pressed,moved = self.drag
                if abs(y-oy)>=self.step*.55:
                    n=round((oy-y)/self.step)
                    self.scroll(n)
                    self.drag=(ox,oy-n*self.step,pressed,True)
                elif self.page in ("detail","diff","desk.diff") and abs(x-ox)>24 and not self.hidden:
                    self.horizontal=max(0,min(max(map(len,self.body),default=0)-1,self.horizontal+int((ox-x)/9)))
                    self.drag=(x,oy,pressed,True)
                    self.dirty=True
            if self.hover!=target:
                self.hover=target
                self.dirty=True
        elif event=="up":
            state,self.drag=self.drag,None
            if state and not state[3] and state[2]==target:
                self.action_for(target)
        elif event=="right" and target and target.startswith("file:"):
            self.action_for(target.replace("file:","select:"))
        elif event in ("wheel_up","wheel_down") and not self.busy:
            self.scroll(-3 if event=="wheel_up" else 3)

    def draw(self, cr, width, height):
        import view
        view.draw(self,cr,width,height)
