# SPDX-License-Identifier: GPL-3.0-or-later
"""Responsive desktop and portrait layouts for the private Debian display."""
from datetime import datetime
import math
import os

from paint import Canvas
from explorer import amount

BG, CARD, LIFT, LINE = 0x0C111A,0x151F2D,0x1D2C3D,0x293848
INK, SOFT, MUTE = 0xF1F6FE,0xB0C2D7,0x91A6BE
MINT, TEAL, DARK = 0x79E4C0,0x193934,0x062824
BLUE, LILAC, GOLD, RED = 0x8FC7FF,0xC2A8FF,0xFFC687,0xFFA8A4


def date_label(e):
    try:
        dt = datetime.fromtimestamp(e.mtime_ns/1e9)
        days = (datetime.now().date()-dt.date()).days
        return ("Hoy " if days==0 else "Ayer ") + dt.strftime("%H:%M") if days in (0,1) else dt.strftime("%d/%m/%y")
    except (ValueError, OSError, OverflowError):
        return ""


def kind(path):
    ext = os.path.splitext(path)[1].lower()[1:]
    if ext in ("svg","png","gif","jpg","jpeg","webp","mkv","mp4","wav","mp3"):
        return LILAC,0x30293F,1
    if ext in ("zip","tgz","gz","tar","bz2","xz","rar","7z"):
        return GOLD,0x382F25,2
    if ext in ("json","py","toml","js","ts","java","c","cpp","sh","css","html","kt","yaml","yml","conf","ini"):
        return BLUE,0x1A3147,3
    if ext in ("pdf","pptx","odp"):
        return RED,0x38262E,0
    return MINT,TEAL,0


def glyph(c,path,x,y):
    ink,bg,t = kind(path)
    c.box(x-19,y-19,38,38,bg,11)
    def p(*coords):
        c.path([(x+a,y+b) for a,b in coords],ink,1.65)
    if t==1:
        c.box(x-10,y-9,20,18,ink,3,1.6)
        c.ring(x-4,y-3,2,ink,0)
        p((-9,6),(-1,0),(2,3),(6,-1),(10,4))
    elif t==2:
        c.box(x-9,y-6,18,16,ink,2,1.6)
        c.box(x-10,y-10,20,5,ink,1,1.6)
        p((-3,0),(3,0))
    elif t==3:
        p((-6,-6),(-11,0),(-6,6))
        p((6,-6),(11,0),(6,6))
        p((2,-9),(-2,9))
    else:
        p((-8,10),(-8,-10),(2,-10),(8,-4),(8,10),(-8,10))
        p((2,-10),(2,-4),(8,-4))
        p((-4,1),(4,1))
        p((-4,5),(2,5))


class Panel:
    def __init__(self,a,c,w,h):
        self.a,self.c,self.w,self.h = a,c,w,h
        self.small = w < 545
        self.tight = h < 450
        self.pad = 14 if self.small else 24
        self.size = w-2*self.pad
        a.hits.clear()

    def hit(self,key,x,y,w,h):
        self.a.hits.append((key,x,y,w,h))

    def button(self,key,label,x,y,w,h=42,strong=False,active=False):
        hot = self.a.hover == key
        bg = (0xA0F4D6 if hot else MINT) if strong else (TEAL if active else 0x2C4056 if hot else LIFT)
        self.c.box(x,y,w,h,bg,11)
        self.c.text(label,x+5,y+h/2,w-10,DARK if strong else MINT if active else INK,
                    14 if w<100 else 15,True,.5)
        self.hit(key,x,y,w,h)

    def back(self,y,key="back"):
        x = self.pad
        self.button(key,"",x,y,44)
        self.c.path([(x+25,y+13),(x+17,y+21),(x+25,y+29)],INK,2.4)

    def heading(self):
        a,c,p,w = self.a,self.c,self.pad,self.w
        y = 28 if self.tight else 39
        c.box(p,y-20,40,40,MINT,12)
        c.path([(p+9,y-8),(p+17,y-8),(p+20,y-5),(p+31,y-5),(p+31,y+8),(p+9,y+8)],DARK,0)
        c.path([(p+13,y-1),(p+27,y-1)],MINT,1.8)
        limit = self.size - (402 if w>=610 else 309 if w>=500 else 212)
        if limit >= 139:
            c.text("Archivos",p+49,y,limit-52,INK,18 if limit<173 else 23,True)
        # One tap on the folder covers the file list even on narrow screens.
        self.hit("hide",p,y-21,44,42)
        self.button("desk.home","Proyectos",w-p-212,y-21,95,42,True)
        if w>=500:
            self.button("desk.new","+ Nuevo",w-p-309,y-21,89)
        if w>=610:
            self.button("hide","Ocultar",w-p-402,y-21,84)
        self.button("guide","Guía",w-p-110,y-21,58)
        self.button("refresh","",w-p-44,y-21,44)
        x = w-p-22
        c.ring(x,y,9,SOFT,2.1,-.4,4.92)
        c.path([(x-2,y-14),(x+3,y-9),(x-2,y-5)],SOFT,2)
        return 2*y

    def tabs(self, y):
        c,a,p = self.c,self.a,self.pad
        c.box(p,y,self.size,47,CARD,14)
        labels = ["Recientes","Grandes","Texto","Duplicados"]
        widths = [1.01,.92,.79,1.15]
        left = p+4
        for i,label in enumerate(labels):
            length = (self.size-8)*widths[i]/sum(widths)
            key="mode:"+str(i)
            if a.mode==i:
                c.box(left,y+4,length,39,TEAL,10)
            elif a.hover==key:
                c.box(left,y+4,length,39,LIFT,10)
            c.text(label,left+1,y+23,length-2,MINT if i==a.mode else SOFT,
                   13 if self.small else 15,True,.5)
            self.hit(key,left,y,length,47)
            left += length
        return y+55

    def search(self,y):
        a,c,p = self.a,self.c,self.pad
        b = 94 if a.mode==3 else 82
        length = self.size-b-8 if a.mode>1 else self.size
        c.box(p,y,length,46,CARD,13)
        c.box(p+.8,y+.8,length-1.6,44.4,MINT if a.query_focus else LINE,13,1.55)
        self.hit("find",p,y,length,46)
        c.ring(p+21,y+21,7,MUTE,1.85)
        c.path([(p+26,y+26),(p+31,y+31)],MUTE,1.85)
        x=p+42
        if not a.query:
            hint = "Buscar dentro del texto" if a.mode==2 else "Filtrar por nombre o carpeta"
            if self.small and a.mode in (2,3):
                hint = "Buscar en el texto" if a.mode==2 else "Nombre o carpeta"
            c.text(hint,x,y+23,length-52-(66 if not self.small else 0),MUTE,15)
            if not self.small:
                c.text("Ctrl  F",p+length-76,y+23,59,MUTE,13,True,1)
        else:
            right=length-86
            if a.query_focus and a.replace:
                c.box(x-2,y+9,right+4,28,0x375369,5)
            if a.query_focus:
                before = a.query[:a.cursor]
                off = c.text(before,x,y+23,max(8,right-2),INK,15,tail=True)
                c.box(x+off,y+13,1.5,20,MINT)
                c.text(a.query[a.cursor:],x+off+2,y+23,right-off-2,INK)
            else:
                c.text(a.query,x,y+23,right,INK)
            rx=p+length-22
            for sign in (-1,1):
                c.path([(rx-5,y+23-sign*5),(rx+5,y+23+sign*5)],SOFT)
            self.hit("erase",rx-20,y,42,46)
        if a.mode>1:
            self.button("go","Buscar" if a.mode==2 else "Analizar",p+self.size-b,y,b,46,True)
        return y+46

    def rows(self,y):
        a,c,p,w = self.a,self.c,self.pad,self.w
        rows=a.rows
        if a.scope:
            delta = 40 if self.tight else 48
            self.button("desk.clear","×",p,y+4,36,delta-5)
            self.button("desk.new","+ Nota",w-p-72,y+4,72,delta-5,True)
            self.button("desk.launch","Abrir",w-p-143,y+4,65,delta-5)
            pinned = a.scope in a.desk.pins
            self.button("desk.pin","Soltar" if pinned else "Fijar",w-p-207,y+4,58,delta-5,active=pinned)
            c.text("~/"+a.scope,p+44,y+delta/2+2,self.size-257,BLUE,14,True,tail=True)
            y+=delta
        if a.marked:
            self.actions()
        bottom=self.h-(68 if a.marked else 35 if not self.tight else 8)
        if not rows:
            top = y+6
            center = (top+bottom)/2
            label,desc = ("No hay archivos visibles","Trae un documento desde el panel de Android.")
            if a.entries:
                label,desc = "Sin coincidencias","Prueba otra palabra o borra el filtro."
            if a.mode==2:
                label,desc = "Buscar en el contenido","Escribe una frase y pulsa Buscar. Solo texto UTF-8."
            if a.mode==3:
                label,desc = "Detectar copias idénticas","Analizar compara las huellas SHA-256 sin borrar archivos."
            if not a.busy and bottom-top>40:
                if bottom-top>155:
                    glyph(c,"file.md",w/2,center-40)
                    center+=14
                if a.partial:
                    desc = "Revisión parcial. Se omitieron algunos archivos."
                c.text(label,p,center-10,self.size,INK,17,True,.5)
                c.text(desc,p,center+17,self.size,MUTE,13 if self.small else 15,False,.5)
            return
        total = len(rows)
        if bottom-y>=100:
            label = ("Líneas" if a.mode==2 else "Archivos") + "  ·  " + f"{total:,}".replace(",",".")
            if a.partial:
                label += "  ·  Parcial"
            c.text(label,p+2,y+21,self.size-94,GOLD if a.partial else SOFT,14,True)
            if a.mode!=2:
                c.text(a.visible_size(),p+self.size-95,y+21,93,MUTE,14,False,1)
            y+=41
        # Whole rows and equally sized touch targets after a resize.
        step = 54 if self.tight else 68
        old_showing = a.list_showing
        a.showing = a.list_showing = max(1, round((bottom-y)/step))
        a.step = step = (bottom-y)/a.showing
        if old_showing != a.showing or a.reveal_index:
            a.top = max(0,min(a.index, max(a.top, a.index-a.showing+1)))
            a.reveal_index = False
        a.top = min(a.top,max(0,total-a.showing))
        c.box(p,y,self.size,bottom-y,CARD,15)
        c.crop(p,y,self.size,bottom-y)
        for i in range(a.top,min(total,a.top+a.showing+1)):
            row = rows[i]
            e = row.entry
            key,sel = "file:"+str(i),"select:"+str(i)
            r=y+(i-a.top)*step
            if r>=bottom: break
            center=r+step/2
            on = e.path in a.marked
            if on or a.hover in (key,sel) or (a.index==i and not a.query_focus):
                c.box(p+2,r+2,self.size-4,step-4,TEAL if on else LIFT,12)
            if a.index==i and not a.query_focus:
                c.box(p+2,center-12,3,24,MINT,1.5)
            cx=p+25
            c.box(cx-10,center-10,20,20,MINT if on else 0x61768E,6,0 if on else 1.5)
            if on:
                c.path([(cx-5,center),(cx-1,center+4),(cx+6,center-4)],DARK,2.3)
            x=p+48
            if w>=445:
                glyph(c,e.path,x+18,center)
                x+=51
            right=w-p-21
            title=os.path.basename(e.path)
            parent=os.path.dirname(e.path)
            details=("~/" + parent) if parent else "~/"
            if row.number:
                details=f"Línea {row.number}  ·  " + row.hint
            elif row.hint:
                details=row.hint+"  ·  "+details
            elif self.small:
                details=date_label(e)+"  ·  "+details
            shift=11 if self.tight else 12
            c.text(title,x,center-shift,right-x-82,INK,15 if self.small else 16,True)
            c.text(details,x,center+shift,right-x-(0 if self.small else 95),
                   BLUE if row.number else GOLD if row.hint else SOFT,13 if self.small else 14)
            c.text(amount(e.size),right-86,center if self.small else center-shift,86,INK,14,True,1)
            if not self.small:
                c.text(date_label(e),right-91,center+shift,91,MUTE,13,False,1)
            if i+1<total:
                c.box(x,r+step-1,right-x,1,LINE)
            self.hit(key,p,r,self.size,min(step,bottom-r))
            self.hit(sel,p,r,47,min(step,bottom-r))
        c.uncrop()
        self.scrollbar(total,y,bottom,a.top)
        if not a.marked and not self.tight:
            c.text("Marca archivos para comparar o crear un ZIP" if self.small else
                   "Espacio   Marcar      ·      Intro   Vista previa      ·      F5   Actualizar",p,bottom+17,self.size,MUTE,13,False,.5)

    def actions(self):
        a,c,p = self.a,self.c,self.pad
        n=len(a.marked)
        y=self.h-56
        right=self.w-p
        self.button("pack","Crear ZIP",right-107,y,107,44,True)
        right-=115
        if n==2:
            self.button("compare","Comparar",right-99,y,99,44)
            right-=107
        self.button("clear","×",p,y,41,44)
        caption = f"{n} elegidos" if n!=1 else "1 elegido"
        if right-p-52 < 94:
            caption = f"{n} sel."
        c.text(caption,p+52,y+13,right-p-52,INK,14,True)
        c.text(amount(sum(e.size for e in a.marked.values())),p+52,y+33,right-p-52,SOFT,13)

    def scrollbar(self,total,y,bottom,top):
        if total>self.a.showing:
            h=bottom-y-16
            size=max(20,h*self.a.showing/total)
            self.c.box(self.w-self.pad-8,y+8+(h-size)*top/(total-self.a.showing),3,size,0x73859B,2)

    def page(self):
        a,c,p = self.a,self.c,self.pad
        y=10 if self.tight else 18
        self.back(y,"refresh" if a.page=="packed" else "desk.back" if a.page=="desk.diff" else "back")
        titles={"guide":"Guía de Archivos","desk.diff":"Cambios del documento","diff":"Comparar versiones","confirm":"Crear ZIP",
                "hash":"SHA-256","installed":"Terminal de Debian","packed":"ZIP verificado"}
        title=titles.get(a.page) or os.path.basename(a.subject.path)
        c.text(title,p+58,y+21,self.size-58,INK,19 if self.small else 22,True)
        y+=56
        if a.page in ("guide","installed","packed"):
            self.guide(y)
            return
        bottom=self.h-13
        if a.page in ("detail","hash"):
            c.text("~/" + a.subject.path,p+2,y+10,self.size-95,MUTE,14,tail=True)
            c.text(amount(a.subject.size),self.w-p-93,y+10,92,SOFT,14,True,1)
            y+=32
            options=[("mark","Marcado" if a.subject.path in a.marked else "Marcar"),
                     ("digest","SHA-256"),("locate","Carpeta"),("project","Proyecto")]
            span=(self.size-18)/4
            for i,(key,label) in enumerate(options):
                self.button(key,label,p+i*(span+6),y,span,active=key=="mark" and label=="Marcado")
            y+=49
            if a.page=="detail":
                pinned = os.path.dirname(a.subject.path) in a.desk.pins
                quick=[("desk.edit","Editar"),("desk.save","Guardar versión" if self.size>=465 else "Guardar"),
                       ("desk.history","Historial"),("desk.pin","Soltar" if pinned else "Fijar")]
                spans=(.21,.36,.25,.18)
                bx=p
                for (key,label),ratio in zip(quick,spans):
                    length=(self.size-18)*ratio
                    self.button(key,label,bx,y,length,41,strong=key=="desk.edit",active=key=="desk.pin" and pinned)
                    bx+=length+6
                y+=49
            if a.page=="detail" and a.line and len(a.rows)>1:
                c.text(f"{a.index+1} de {len(a.rows)}   ·   Línea {a.line}",p+2,y+18,self.size-112,BLUE,14,True)
                for key,sign,pos in (("prev",-1,97),("next",1,46)):
                    x=self.w-p-pos
                    self.button(key,"",x,y,46,36)
                    c.path([(x+23-3*sign,y+10),(x+23+4*sign,y+18),(x+23-3*sign,y+26)],INK,2.1)
                y+=46
            if not self.tight:
                bottom-=28
                c.text("Proyecto abre la carpeta y una terminal en ella.",p,bottom+15,self.size,MUTE,13,False,.5)
        elif a.page=="confirm":
            n=len(a.marked)
            c.text(f"{n} archivo"+("s" if n!=1 else "")+"  ·  "+amount(sum(e.size for e in a.marked.values())),
                   p,y+10,self.size,INK,16,True)
            c.text("Se guardará en tu carpeta personal sin cifrar.",p,y+36,self.size,GOLD,14)
            y+=57
            self.button("back","Cancelar",p,bottom-45,112,45)
            self.button("confirm","Crear y verificar",self.w-p-177,bottom-45,177,45,True)
            bottom-=59
        elif a.page in ("diff","desk.diff"):
            c.text("−  Versión guardada" if a.page=="desk.diff" else "−  Primera versión",p+4,y+11,self.size/2-7,RED,14,True)
            c.text("+  Archivo actual" if a.page=="desk.diff" else "+  Segunda versión",p+self.size/2,y+11,self.size/2,MINT,14,True)
            y+=35
        c.box(p,y,self.size,bottom-y,CARD,13)
        if a.page=="hash" and a.body:
            value=a.body[0]
            c.text("SHA-256",p+17,y+19,self.size-34,MINT,14,True)
            chunk=32 if self.size>385 else 16
            for i in range(0,64,chunk):
                c.text(value[i:i+chunk],p+17,y+46+i//chunk*22,self.size-34,INK,17,True,mono=True)
            caption = "Ctrl + V   ·   Pegar huella para comparar"
            if a.verified is not None:
                caption = "La huella coincide" if a.verified else "La huella no coincide"
            c.text(caption,p+17,y+56+(64//chunk)*22,self.size-34,
                   SOFT if a.verified is None else MINT if a.verified else RED,14,a.verified is not None)
            return
        a.step=25
        a.showing=max(1,int((bottom-y-16)//a.step))
        a.detail_top=max(0,min(max(0,len(a.body)-a.showing),a.detail_top))
        c.crop(p+4,y+3,self.size-8,bottom-y-6)
        for i,full in enumerate(a.body[a.detail_top:a.detail_top+a.showing+1]):
            offset=a.detail_top+i
            color=INK
            if a.page in ("diff","desk.diff"):
                color=RED if full.startswith("-") else MINT if full.startswith("+") else BLUE if full.startswith("@@") else SOFT
            center=y+21+i*a.step
            if a.page=="detail" and a.match_position==offset+1:
                c.box(p+6,center-12,self.size-16,24,TEAL,4)
                color=MINT
            text=full[a.horizontal:a.horizontal+450]
            c.text(text,p+14,center,self.size-32,color,14,mono=a.page!="confirm")
        c.uncrop()
        self.scrollbar(len(a.body),y,bottom,a.detail_top)

    def guide(self,y):
        a,c,p=self.a,self.c,self.pad
        if a.page=="packed":
            lines=["Se ha comprobado el contenido del ZIP.","","~/"+a.packed_path,"",
                   "Para exportarlo, abre panel archivos","en el launcher y entra en Intercambio.",
                   "En ~/, pulsa Actualizar, toca el ZIP","y elige Guardar en Android."]
            button="Ver mis archivos"
        elif a.page=="installed":
            lines=["El comando está en tu carpeta personal.","Puedes usarlo sin abrir Xfce.","",
                   a.install_path+" ayuda","","Ejemplo de uso en Bash",a.install_path+" recientes"]
            button="Volver"
        else:
            lines=["Proyectos y versiones","Ctrl + P   ·   Abrir Proyectos","Ctrl + N   ·   Nuevo documento",
                   "Ctrl + H   ·   Historial de versiones","F8   ·   Cubrir o mostrar esta ventana","También puedes tocar el icono","de la carpeta en Archivos.",
                   "Al leer un archivo, Ctrl + S guarda una","versión y Ctrl + E permite editarlo.",
                   "Las versiones se guardan sin cifrar.","","Buscar","Ctrl + F   ·   Nombre o carpeta","Ctrl + 1 a 4   ·   Cambiar de vista","Enter   ·   Buscar o ver el documento",
                   "F3 / Mayús + F3   ·   Otra coincidencia","F5   ·   Actualizar la lista","","Trabajar con archivos","Espacio o clic derecho   ·   Marcar",
                   "Ctrl + D   ·   Comparar dos textos","Ctrl + B   ·   Preparar un ZIP",
                   "Proyecto   ·   Abrir carpeta y terminal","Esc   ·   Atrás o cancelar","","Terminal de Debian",
                   "En Xfce, escribe ps-archivos ayuda.","Para usarlo fuera de Xfce, guarda una","copia en ~/.local/bin/ps-archivos.",
                   "Si conservas la copia de la 35, usa","~/.local/bin/ps-archivos-36",
                   "Tus comandos se conservan intactos."]
            button="Guardar comando para Debian"
        a.body=lines
        a.step=22 if self.small else 24
        bottom=self.h-74
        a.showing=max(1,int((bottom-y-20)//a.step))
        a.detail_top=min(max(0,len(lines)-a.showing),a.detail_top)
        c.box(p,y,self.size,bottom-y,CARD,13)
        for i,s in enumerate(lines[a.detail_top:a.detail_top+a.showing]):
            heading=(s in ("Proyectos y versiones","Buscar","Trabajar con archivos","Terminal de Debian") or s.startswith("~"))
            c.text(s,p+15,y+22+i*a.step,self.size-28,MINT if heading else INK,14 if self.small else 16,
                   heading,mono=s.startswith("~"))
        self.scrollbar(len(lines),y,bottom,a.detail_top)
        self.button("install" if a.page=="guide" else "refresh" if a.page=="packed" else "back",button,p,self.h-59,self.size,45,True)

    def render(self):
        c,a,p=self.c,self.a,self.pad
        c.box(0,0,self.w,self.h,BG)
        if a.hidden:
            from deskview import curtain
            curtain(self)
            return
        if a.page.startswith("desk.") and a.page!="desk.diff":
            from deskview import DeskView
            DeskView(self).draw()
        elif a.page=="list":
            self.rows(self.search(self.tabs(self.heading())))
        else:
            self.page()
        if a.busy:
            a.hits.clear()
            y=self.h/2-38
            c.box(p-1,y,self.size+2,76,0x375569,17)
            c.box(p,y+1,self.size,74,0x142535,16)
            start=a.spinning*math.pi/6
            c.ring(p+25,y+38,10,MINT,3,start,start+4.4)
            c.text(a.action,p+48,y+38,self.size-159,INK,15,True)
            self.button("stop","Cancelar",self.w-p-105,y+17,94)
        elif a.notification:
            width = max(24,int((self.size-30)/9))
            import textwrap
            lines = textwrap.wrap(a.notification,width=width)[:4]
            height = 22*len(lines)+20
            y=self.h-height-(72 if a.page.startswith("desk.") or a.page=="list" and a.marked else 15)
            c.box(p,y,self.size,height,0x355561,12)
            for i,line in enumerate(lines):
                c.text(line,p+10,y+20+i*22,self.size-20,INK,14,True,.5)
            self.hit("dismiss",p,y,self.size,height)


def draw(app,cr,width,height):
    zoom=min(1.32 if height>width*1.1 else 1.08,width/382,height/342)
    zoom=max(.16,zoom)
    app.zoom=zoom
    canvas=Canvas(cr,zoom)
    try:
        Panel(app,canvas,width/zoom,height/zoom).render()
    finally:
        canvas.close()
