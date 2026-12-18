# SPDX-License-Identifier: GPL-3.0-or-later
"""Project and revision screens. All filesystem work is submitted to the UI worker."""
from __future__ import annotations

import os
import unicodedata

import bundle
import catalog
import history
import projects


TYPES = ("nota", "tareas", "informe", "texto")


def inventory(home, entries, stop, extra=(), pinned=None):
    """Derive a folder view from the existing scan. Nothing is written here."""
    if pinned is None:
        pinned = projects.pins(home)
    groups = {}
    for i, item in enumerate(entries):
        if not i % 128 and stop():
            raise InterruptedError()
        parent = os.path.dirname(item.path)
        # Keep a project reachable even if its own documents live in subfolders.
        if parent:
            groups.setdefault(parent.split("/", 1)[0], None)
            groups.setdefault(parent, None)
    paths = list(dict.fromkeys([*pinned, "", *groups, *extra]))
    try:
        info = os.statvfs(home)
        available = info.f_bavail * info.f_frsize
    except OSError:
        available = None
    return pinned, paths, available


def editing_allowed(home, item, stop):
    if item.size > 2 << 20:
        raise ValueError("El editor admite textos UTF-8 de hasta 2 MiB.")
    # Check the whole file, not just the first few lines of a binary payload.
    source = bundle._text(home, item, 2 << 20, stop)
    if any(ord(c) < 32 and c not in "\r\n\t" for c in source):
        raise ValueError("El documento contiene caracteres de control.")


class Workspace:
    def __init__(self, app):
        self.app = app
        self.folders = []
        self.pins = []
        self.available = None
        self.revisions = []
        self.revision = None
        self.origin = "list"
        self.subject = None
        self.form_kind = "nota"
        self.name = ""
        self.cursor = 0
        self.selected = False
        self.folder = ""
        self.check_ok = False
        self.index = self.offset = 0
        self.filter_path = None
        self.pending_edit = False
        self.result = ""

    def enter(self, page, body=""):
        self.app.show("desk." + page, body)
        self.app.hits.clear()
        self.app.hover = None

    def remember(self):
        a = self.app
        if not a.page.startswith("desk."):
            self.origin = "detail" if a.page in ("detail", "hash") else "list"
            self.subject = a.subject if self.origin == "detail" else None

    def back(self):
        a = self.app
        if a.page == "desk.diff":
            self.enter("revision")
        elif a.page == "desk.revision":
            self.enter("history")
        elif a.page == "desk.result":
            self.select_folder("")
        elif a.page in ("desk.new", "desk.save", "desk.history") and self.origin == "home":
            self.enter("home")
            self.index = self.offset = 0
        elif a.page != "desk.home" and self.origin == "detail" and a.rows:
            a.back()
            a.inspect()
        else:
            a.back()

    def home(self, refresh=False):
        a = self.app
        if a.pending is not None:
            a.filter()
        def load(stop):
            data = a.scan(stop) if refresh else (a.entries, a.scan_partial, a.directories, None)
            return data, inventory(a.home, data[0], stop, data[2], data[3])
        def loaded(payload):
            data, (self.pins, self.folders, self.available) = payload
            if refresh:
                a.adopt(data)
            self.origin = "home"
            self.enter("home")
            self.index = self.folders.index(a.scope) if a.scope and a.scope in self.folders else 0
            self.offset = 0
        a.start("Abriendo proyectos",load,loaded)

    def form(self, kind, folder):
        self.remember()
        self.folder = folder
        self.form_kind = kind
        self.name = ""
        self.cursor = 0
        self.selected = False
        self.enter("new")

    def input(self, value):
        if self.app.page != "desk.new":
            return
        if not value or any(unicodedata.category(c) in ("Cc","Cs","Cf","Zl","Zp") or c in "/\\:" for c in value):
            self.app.note("Escribe un nombre sin ruta.")
            return
        name, pos = ("", 0) if self.selected else (self.name, self.cursor)
        new = name[:pos] + value + name[pos:]
        if len(new.encode("utf-8")) > 165:
            self.app.note("El nombre es demasiado largo.")
            return
        self.name, self.cursor = new, pos + len(value)
        self.selected = False
        self.app.notification = ""
        self.app.dirty = True

    def select_folder(self, path, reload=False, feedback=""):
        a = self.app
        a.back()
        a.scope = path
        a.mode = 0
        a.queries = [""] * 4
        a.filter()
        if reload:
            a.reload(feedback)
        elif feedback:
            a.note(feedback)

    def open_editor(self, entry):
        a = self.app
        try:
            if catalog.resolve(a.home, entry.path) != entry:
                raise OSError()
            a.spawn(["/usr/bin/mousepad", os.path.join(a.home,entry.path)])
            return True
        except OSError:
            return False

    def create(self):
        a = self.app
        kind, name, folder = self.form_kind, self.name.strip(), self.folder
        if not name or name.startswith(".") or self.name != name:
            a.note("Usa un nombre visible sin espacios en los extremos.")
            return
        def make(stop):
            if stop():
                raise InterruptedError()
            if kind == "proyecto":
                return projects.new_project(a.home,name)
            return projects.create(a.home,folder,name,kind)
        def created(item):
            message = "Proyecto creado" if kind == "proyecto" else "Documento creado"
            if not self.open_editor(item):
                message += ". Ábrelo desde su carpeta."
            self.select_folder(os.path.dirname(item.path),True,message)
        a.start("Creando proyecto" if kind=="proyecto" else "Creando documento",make,created)

    def pin(self, path):
        a = self.app
        old = a.page
        def action(stop):
            if stop():
                raise InterruptedError()
            active = projects.toggle(a.home,path)
            return active, inventory(a.home, a.entries, lambda:False, a.directories)
        def changed(payload):
            active,(self.pins,self.folders,self.available) = payload
            if old == "desk.home":
                self.index = self.folders.index(path) if path in self.folders else 0
                self.scroll(0, self.index)
            a.note("Carpeta fijada en Proyectos" if active else "Carpeta retirada de favoritos")
        a.start("Guardando favoritos", action, changed)

    def launch(self, path):
        a = self.app
        def open_folder(folder):
            try:
                a.open_folder(folder,True)
            except OSError:
                a.note("No se pudo abrir el proyecto.")
        a.start("Comprobando carpeta",lambda stop:projects.validate(a.home,path),open_folder)

    def history(self, path=None):
        self.remember()
        a = self.app
        def loaded(items):
            self.revisions = items
            self.filter_path = path
            self.index = self.offset = 0
            self.enter("history")
        a.start("Leyendo versiones",lambda stop:history.revisions(a.home,stop,path),loaded)

    def save(self):
        a, item, edit = self.app, self.subject, self.pending_edit
        def work(stop):
            if edit:
                editing_allowed(a.home,item,stop)
            return history.snapshot(a.home,item,stop)
        def saved(revision):
            self.revision = revision
            self.check_ok = True
            if edit:
                launched = self.open_editor(item)
                a.back()
                a.note("Versión guardada. Actualiza con F5 al terminar." if launched else
                       "Versión guardada. No se pudo abrir el editor.")
            else:
                self.index = self.offset = 0
                self.filter_path = item.path
                self.revisions = [revision]
                self.enter("revision")
                self.just_saved = True
        a.start("Guardando versión",work,saved)

    def revision_action(self, verb):
        a, record = self.app, self.revision
        self.check_ok = False
        if verb == "restore":
            def recovered(path):
                self.result = path
                self.enter("result")
                a.scope = ""
                a.queries = [""]*4
                a.mode = 0
            a.start("Verificando y recuperando",lambda stop:history.restore(a.home,record.token,stop,expected=record),recovered)
        elif verb == "check":
            def checked(actual):
                self.check_ok = actual == record.sha256
                if not self.check_ok:
                    a.note("La huella de esta copia ha cambiado.")
            a.start("Verificando versión",lambda stop:history.check(a.home,record.token,stop,expected=record),checked)
        elif verb == "changes":
            a.start("Comparando con el original",lambda stop:history.compare(a.home,record.token,stop,expected=record),
                    lambda data:self.enter("diff",data))

    def action(self, command):
        a = self.app
        page = a.page
        if command == "back" and page.startswith("desk."):
            if page == "desk.result":
                self.select_folder("",True)
            elif page == "desk.revision" and getattr(self,"just_saved",False):
                self.just_saved = False
                self.history(self.filter_path)
            else:
                self.back()
        elif page == "list":
            if command == "home":
                self.home()
            elif command == "clear":
                self.select_folder("")
            elif command == "new":
                self.form("nota",a.scope)
            elif command == "launch":
                self.launch(a.scope)
            elif command == "pin":
                self.pin(a.scope)
            elif command == "history":
                self.history()
        elif page in ("detail","hash") and a.subject:
            if command == "pin":
                self.pin(os.path.dirname(a.subject.path))
            elif command == "history":
                self.history(a.subject.path)
            elif command in ("edit","save"):
                self.remember()
                self.pending_edit = command=="edit"
                self.enter("save")
        elif page == "desk.home":
            if command == "update":
                self.home(refresh=True)
            elif command == "history":
                self.history()
            elif command == "project":
                self.form("proyecto","")
            elif command == "new":
                self.form("nota",self.folders[self.index] if self.folders else a.scope)
            elif command == "all":
                self.select_folder("")
            elif ":" in command:
                verb, idx = command.split(":",1)
                if not idx.isdecimal() or not 0 <= int(idx) < len(self.folders):
                    return
                self.index = int(idx)
                path = self.folders[self.index]
                if verb == "pin":
                    self.pin(path)
                elif verb == "launch":
                    self.launch(path)
                elif verb == "folder":
                    self.select_folder(path)
        elif page == "desk.new":
            if command in TYPES and self.form_kind != "proyecto":
                self.form_kind = command
            elif command == "submit":
                self.create()
            elif command == "erase":
                self.name = ""
                self.cursor = 0
                self.selected = False
        elif page == "desk.save" and command == "confirm":
            self.save()
        elif page == "desk.history":
            if command == "global":
                self.history()
            elif command == "update":
                self.history(self.filter_path)
            elif command.startswith("rev:") and command[4:].isdecimal():
                index = int(command[4:])
                if 0 <= index < len(self.revisions):
                    self.index = index
                    self.revision = self.revisions[index]
                    self.just_saved = self.check_ok = False
                    self.enter("revision")
        elif page == "desk.revision":
            self.revision_action(command)
        elif page == "desk.result" and command == "folder":
            try:
                a.open_folder(projects.validate(a.home,""),False)
            except (OSError,ValueError):
                a.note("No se pudo abrir la carpeta.")

    def scroll(self, delta, selected=None):
        a = self.app
        total = len(self.folders if a.page=="desk.home" else self.revisions)
        last = max(0,total-a.showing)
        if selected is None:
            self.offset = max(0,min(self.offset+delta,last))
            self.index = min(max(0,total-1),max(self.offset,min(self.index,self.offset+a.showing-1)))
        else:
            self.index = min(max(0,total-1),max(0,selected))
            self.offset = max(0,min(last,min(self.index,max(self.offset,self.index-a.showing+1))))
        a.dirty = True

    def key(self,key,text,ctrl,shift):
        a = self.app
        enter = key in ("Return","KP_Enter")
        k = key.lower()
        if key == "Escape":
            self.action("back")
            return
        if a.page == "desk.new":
            if ctrl and k=="a":
                self.selected = True
            elif enter:
                self.create()
            elif key in ("BackSpace","Delete"):
                if self.selected:
                    self.action("erase")
                elif key=="BackSpace" and self.cursor:
                    self.name = self.name[:self.cursor-1] + self.name[self.cursor:]
                    self.cursor -= 1
                elif key=="Delete":
                    self.name = self.name[:self.cursor] + self.name[self.cursor+1:]
            elif key in ("Home","End","Left","Right"):
                self.selected = False
                self.cursor = min(len(self.name),max(0,{"End":len(self.name),"Home":0,
                    "Left":self.cursor-1,"Right":self.cursor+1}[key]))
            elif key=="Tab" and self.form_kind in TYPES:
                self.form_kind = TYPES[(TYPES.index(self.form_kind)+(-1 if shift else 1))%len(TYPES)]
            elif not ctrl and text:
                self.input(text)
            a.dirty = True
        elif key=="BackSpace":
            self.action("back")
        elif a.page in ("desk.home","desk.history"):
            home = a.page == "desk.home"
            if key in ("Up","Down","Page_Up","Page_Down","Prior","Next","Home","End"):
                self.scroll(0,{"Home":0,"End":100000,"Up":self.index-1,"Down":self.index+1,
                              "Prior":self.index-a.showing,"Page_Up":self.index-a.showing}.get(key,self.index+a.showing))
            elif enter:
                self.action(("folder:" if home else "rev:")+str(self.index))
            elif key=="F5":
                self.action("update")
            elif home and key=="space":
                self.action("pin:"+str(self.index))
            elif home and ctrl and k in ("t","n","h"):
                self.action({"t":"launch:"+str(self.index),"n":"project" if shift else "new","h":"history"}[k])
        elif a.page=="desk.diff":
            if key in ("Up","Down","Page_Up","Page_Down","Prior","Next","Home","End"):
                a.scroll({"Home":-100000,"End":100000,"Up":-1,"Down":1,
                          "Prior":-a.showing,"Page_Up":-a.showing}.get(key,a.showing))
            elif key in ("Left","Right"):
                a.horizontal=max(0,min(max(map(len,a.body),default=0)-1,a.horizontal+(12 if key=="Right" else -12)))
                a.dirty = True
        elif a.page=="desk.revision" and k in ("v","d","r"):
            self.action({"v":"check","d":"changes","r":"restore"}[k])
        elif enter and a.page in ("desk.save","desk.result"):
            self.action("confirm" if a.page=="desk.save" else "back")
