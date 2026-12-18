# SPDX-License-Identifier: GPL-3.0-or-later
"""Touch targets and keyboard selection for Penguin Proyectos."""
from datetime import datetime
import math
import os

from explorer import amount
from view import INK, SOFT, MUTE, CARD, LIFT, MINT, DARK, TEAL, BLUE, LILAC, GOLD, RED, LINE, glyph
from workspace import TYPES


def stamp(when):
    try:
        return datetime.fromtimestamp(when).strftime("%d/%m/%Y · %H:%M")
    except (OSError,ValueError,OverflowError):
        return "Fecha desconocida"


def emblem(c,x,y,small=False):
    for dx,dy,w,h,color in ((0,0,14,30,MINT),(18,0,14,13,BLUE),(18,17,14,13,LILAC)):
        c.box(x+dx,y+dy,w,h,color,3)


def curtain(panel):
    c,w,h = panel.c,panel.w,panel.h
    emblem(c,w/2-16,h/2-90)
    c.text("Vista oculta",0,h/2-20,w,INK,23,True,.5)
    c.text("Solo se cubre esta ventana",0,h/2+12,w,MUTE,15,False,.5)
    panel.button("unhide","Volver  ·  F8",w/2-85,h/2+50,170,48,True)


class DeskView:
    def __init__(self, panel):
        self.p = panel
        self.c = panel.c
        self.a = panel.a
        self.d = panel.a.desk
        self.left = panel.pad
        self.right = panel.w-panel.pad
        self.width = panel.size
        self.floor = panel.h-(10 if panel.tight else 18)
        self.wide = self.width >= 520
        self.tight = panel.tight

    def btn(self,key,label,x,y,w,h=44,strong=False,on=False):
        self.p.button("desk."+key,label,x,y,w,h,strong,on)

    def title(self,title,mode=""):
        p,c,x,b=self.p,self.c,self.left,self.right
        y = 8 if self.tight else 17
        p.back(y,"desk.back")
        end = b
        if mode:
            self.btn("update","",b-42,y,42,42)
            c.ring(b-21,y+21,9,SOFT,2.1,-.4,4.92)
            c.path([(b-23,y+7),(b-17,y+12),(b-23,y+16)],SOFT,2)
            end=b-53
            if mode=="home":
                self.btn("history","Versiones",end-100,y,100,42)
                end-=107
            elif self.d.filter_path:
                self.btn("global","Todas",end-75,y,75,42)
                end-=84
        c.text(title,x+57,y+21,end-x-58,INK,20 if self.p.small else 23,True)
        return y + (51 if self.tight else 61)

    def rowset(self,y,n,folders):
        a,d,c=self.a,self.d,self.c
        x,b,size=self.left,self.right,self.width
        bottom=self.floor
        if bottom-y>208 and not self.tight:
            caption = ("Espacio   Fijar     ·     Intro   Archivos     ·     Ctrl + T   Abrir" if self.wide else
                       "Pulsa la estrella para fijar una carpeta") if folders else "Abre una versión para compararla o recuperarla"
            c.text(caption,x,bottom-10,size,MUTE,13,False,.5)
            bottom-=31
        room=bottom-y
        a.showing=max(1,int(room/(51 if self.tight else 63)))
        a.step=min(76,room/a.showing)
        d.offset=max(0,min(max(0,n-a.showing),min(d.index,max(d.offset,d.index-a.showing+1))))
        c.box(x,y,size,room,CARD,16)
        if not n:
            c.text("Aún no hay versiones",x,y+room/2-14,size,INK,17,True,.5)
            c.text("Abre un archivo y pulsa Guardar.",x,y+room/2+15,size,MUTE,14,False,.5)
            return
        for i in range(d.offset,min(n,d.offset+a.showing)):
            pos=y+(i-d.offset)*a.step
            mid=pos+a.step/2
            key="desk."+("folder:" if folders else "rev:")+str(i)
            marked = i==d.index
            if marked or a.hover==key:
                c.box(x+2,pos+2,size-4,a.step-4,TEAL if marked else LIFT,12)
            if marked:
                c.box(x+2,mid-11,3,22,MINT,1.5)
            self.p.hit(key,x,pos,size,a.step)
            if folders:
                path=d.folders[i]
                fixed=path in d.pins
                star=[]
                for j in range(10):
                    r = 11 if j%2==0 else 5
                    star.append((x+28+math.sin(j*math.pi/5)*r,mid-math.cos(j*math.pi/5)*r))
                c.path(star+[star[0]],GOLD if fixed else MUTE,0 if fixed else 1.65)
                self.p.hit("desk.pin:"+str(i),x,pos,53,a.step)
                head=os.path.basename(path) if path else "Carpeta personal"
                sub="~/"+path if path else "Todos los archivos"
                limit = size-167
                c.text(head,x+54,mid-11,limit,INK,15 if self.p.small else 17,True)
                c.text(sub,x+54,mid+11,limit,SOFT,13 if self.p.small else 14,tail=True)
                self.btn("launch:"+str(i),"Abrir",b-93,mid-19,78,38)
            else:
                r=d.revisions[i]
                left=x+15
                if self.wide:
                    glyph(c,r.path,left+18,mid)
                    left+=52
                c.text(os.path.basename(r.path),left,mid-11,b-left-104,INK,16,True)
                c.text(stamp(r.created)+"  ·  ~/"+os.path.dirname(r.path),left,mid+12,b-left-26,SOFT,13)
                c.text(amount(r.size),b-101,mid-11,82,MUTE,13,True,1)
            if i+1<n:
                c.box(x+15,pos+a.step-1,size-30,1,LINE)
        self.p.scrollbar(n,y,bottom,d.offset)

    def home(self):
        y = self.title("Proyectos","home")
        c,x,w,d=self.c,self.left,self.width,self.d
        if not self.tight:
            height=82 if self.wide else 70
            c.box(x,y,w,height,0x182D40,16)
            emblem(c,x+17,y+height/2-15)
            c.text("Tu espacio de trabajo" if self.wide else "Espacio local",x+63,y+height/2-12,w-80,INK,19,True)
            status = f"{len(self.a.entries)} archivos" + (" · Parcial" if self.a.scan_partial else "")
            if d.available is not None:
                status += "   ·   "+amount(d.available)+" libres"
            c.text(status,x+63,y+height/2+13,w-74,SOFT,14 if self.wide else 13)
            y+=height+11
        step=(w-14)/3
        for i,(name,label) in enumerate((("project","+ Proyecto"),("new","+ Nota"),("all","Archivos"))):
            self.btn(name,label,x+i*(step+7),y,step,44,i==0)
        y+=52
        c.text("Carpetas",x+2,y+16,w-129,INK,16,True)
        c.text(("1 fijada" if len(d.pins)==1 else f"{len(d.pins)} fijadas"),self.right-127,y+16,124,GOLD if d.pins else MUTE,14,True,1)
        self.rowset(y+36,len(d.folders),True)

    def history(self):
        c,x,w,d=self.c,self.left,self.width,self.d
        y=self.title("Versiones","history")
        subtitle = "~/"+d.filter_path if d.filter_path else "Copias locales sin cifrar"
        c.text(subtitle,x,y+12,w-95,SOFT,14,tail=True)
        c.text(amount(sum(r.size for r in d.revisions)),self.right-94,y+12,94,MUTE,14,False,1)
        self.rowset(y+35,len(d.revisions),False)

    def form(self):
        c,x,w,d=self.c,self.left,self.width,self.d
        project=d.form_kind=="proyecto"
        y=self.title("Nuevo proyecto" if project else "Nuevo documento")
        if not project:
            step=(w-18)/4
            for i,kind in enumerate(TYPES):
                self.btn(kind,kind.capitalize(),x+i*(step+6),y,step,42,on=kind==d.form_kind)
            y+=51
        c.text("Nombre de la carpeta" if project else "Nombre del archivo",x+1,y+13,w,SOFT,14,True)
        y+=30
        c.box(x,y,w,49,CARD,12)
        c.box(x+1,y+1,w-2,47,MINT,12,1.7)
        if d.selected and d.name:
            c.box(x+11,y+10,w-57,29,0x345570,5)
        if not d.name:
            c.text("Mi proyecto" if project else "Notas de trabajo",x+17,y+24,w-40,MUTE,16)
        else:
            width=w-66
            off=c.text(d.name[:d.cursor],x+15,y+24,width,INK,16,tail=True)
            c.text(d.name[d.cursor:],x+18+off,y+24,width-off-3,INK,16)
            c.box(x+15+off,y+13,1.6,22,MINT)
            c.text("×",self.right-39,y+24,31,SOFT,21,True,.5)
            self.p.hit("desk.erase",self.right-46,y,46,49)
        y+=60
        c.text("En  ~/"+d.folder,x,y+11,w,BLUE,14,True,tail=True)
        y+=34
        descriptions = {
            "proyecto":("README.md", "Documentos, Recursos y Entregas", "Se abrirá el README en Mousepad."),
            "tareas":("Lista de tareas · Markdown", "Organiza lo pendiente y lo terminado."),
            "informe":("Informe · Markdown","Estructura editable para documentar trabajo."),
            "nota":("Nota · Markdown","Documento para tomar apuntes."),
            "texto":("Texto en blanco · TXT","Un archivo listo para escribir.")}
        lines=descriptions[d.form_kind]
        if self.floor-y>146:
            c.box(x,y,w,98,CARD,13)
            for i,line in enumerate(lines):
                c.text(line,x+15,y+21+i*26,w-30,INK if not i else SOFT,15 if not i else 14,not i)
        elif self.floor-y>76:
            c.text(lines[0],x,y+11,w,SOFT,14)
        self.btn("submit","Crear y abrir en Mousepad",x,self.floor-46,w,46,True)

    def save(self):
        c,x,w,d=self.c,self.left,self.width,self.d
        y=self.title("Editar con copia" if d.pending_edit else "Guardar versión")
        c.box(x,y,w,68,CARD,13)
        glyph(c,d.subject.path,x+32,y+34)
        c.text(os.path.basename(d.subject.path),x+62,y+23,w-75,INK,16,True)
        c.text(amount(d.subject.size)+"  ·  ~/"+os.path.dirname(d.subject.path),x+62,y+47,w-75,SOFT,13)
        y+=83
        lines=["Copia local sin cifrar","Se conserva dentro de tu cuenta de Debian.",
               "Podrás recuperarla como otro archivo."]
        if d.pending_edit:
            lines+=["Después se abrirá el original en Mousepad."]
        for i,s in enumerate(lines):
            c.text(s,x+2,y+10+i*24,w-5,GOLD if not i else SOFT,14,not i)
        self.btn("confirm","Guardar versión y editar" if d.pending_edit else "Guardar y comprobar",x,self.floor-46,w,46,True)

    def revision(self):
        c,x,w,d=self.c,self.left,self.width,self.d
        r=d.revision
        y=self.title("Versión guardada" if d.just_saved else "Detalle de versión")
        c.text("~/"+r.path,x+1,y+10,w-3,INK,16,True,tail=True)
        c.text(stamp(r.created)+"   ·   "+amount(r.size),x+1,y+35,w-3,MUTE,14)
        y+=57
        c.box(x,y,w,93,CARD,14)
        c.text("SHA-256 verificado" if d.check_ok else "SHA-256 guardado",x+13,y+20,w-26,MINT if d.check_ok else BLUE,14,True)
        for i in range(2):
            c.text(r.sha256[32*i:32*i+32],x+13,y+47+23*i,w-26,INK,15,mono=True)
        y+=104
        if self.floor-y>128:
            c.text("ID   "+r.token,x,y+12,w,MUTE,14,mono=True)
        if self.floor-y>88:
            c.text("Se recupera como archivo nuevo en ~/",x,self.floor-71,w,SOFT,14)
        self.btn("check","Verificar",x,self.floor-46,w*.25,46)
        self.btn("changes","Cambios",x+w*.25+6,self.floor-46,w*.26,46)
        self.btn("restore","Recuperar copia",x+w*.51+12,self.floor-46,w*.49-12,46,True)

    def result(self):
        c,x,w,d=self.c,self.left,self.width,self.d
        y=self.title("Copia recuperada")
        c.box(x,y,w,98,TEAL,14)
        c.text("Archivo verificado",x+15,y+25,w-30,MINT,16,True)
        c.text("~/"+d.result,x+15,y+56,w-30,INK,15,tail=True)
        c.text("El original se conserva intacto.",x,y+128,w,SOFT,15)
        self.btn("folder","Abrir carpeta",x,self.floor-46,w*.43,46)
        self.btn("back","Ver mis archivos",x+w*.43+8,self.floor-46,w*.57-8,46,True)

    def draw(self):
        {"desk.home":self.home, "desk.new":self.form, "desk.history":self.history,
         "desk.save":self.save, "desk.revision":self.revision,"desk.result":self.result}[self.a.page]()
