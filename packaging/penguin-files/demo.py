# SPDX-License-Identifier: GPL-3.0-or-later
"""Render the production painter with disposable sample documents; no display needed."""
from ctypes import *
import os,time,tempfile
from pathlib import Path
from explorer import Explorer
from paint import cairo,fn,P,I,S

new=fn(cairo,"cairo_image_surface_create",P,I,I,I)
context=fn(cairo,"cairo_create",P,P)
write=fn(cairo,"cairo_surface_write_to_png",I,P,S)
dispose=fn(cairo,"cairo_destroy",None,P)
done=fn(cairo,"cairo_surface_destroy",None,P)


def render(app,path,w,h):
    surface=new(0,w,h)
    cr=context(surface)
    try:
        app.draw(cr,w,h)
        assert not write(surface,os.fsencode(path))
    finally:
        dispose(cr)
        done(surface)


def samples(home):
    for i,(name,body) in enumerate((
        ("Proyectos/Atlas/Plan de despliegue.md","# Proyecto Atlas\n\nEstado: en revisión\n\n## Entrega\n- Revisar la copia\n- Confirmar el inventario\n"),
        ("Proyectos/Atlas/Plan inicial.md","# Proyecto Atlas\n\nEstado: borrador\n\n## Entrega\n- Crear la copia\n- Confirmar el inventario\n"),
        ("Descargas/Manual de instalación.pdf","PDF"*32140),
        ("Documentos/Notas de la reunión.txt","Objetivos de la semana\n\nRevisar el inventario en dos sedes.\n"),
        ("Proyectos/Atlas/estaciones.json",'{"pruebas":2,"producción":1}\n'),
        ("Imágenes/Croquis de la sala.svg","svg"*9099),
        ("Proyectos/Atlas/datos.csv","Ejemplo,8\n"*3010),
        ("Copias/Resumen semanal.zip","zip"*400800),
        ("Copias/Plan inicial.md","# Proyecto Atlas\n\nEstado: borrador\n\n## Entrega\n- Crear la copia\n- Confirmar el inventario\n"))):
        path=home/name
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_text(body)
        t=time.time()-i*i*1800
        os.utime(path,(t,t))


def settle(app):
    while app.busy:
        app.thread.join(3)
        app.tick()


def demo(dest):
    with tempfile.TemporaryDirectory() as tmp:
        samples(Path(tmp))
        ui=Explorer(tmp)
        settle(ui)
        dest.mkdir(exist_ok=True)
        for state, actions in [
            ("home",()),("marks",("select:0","select:1")),("diff",("compare",)),
            ("confirm",("back","pack")),("detail",("back","file:1")),("hash",("digest",)),
            ("guide",("back","guide")),("dupes",("back","clear","mode:3","go")),("text",("mode:2",))]:
            for action in actions:
                ui.action_for(action)
                settle(ui)
            if state=="text":
                ui.paste("inventario")
                ui.action_for("go")
                settle(ui)
            for w,h in ((732,1036),(930,690),(380,600),(700,320)):
                render(ui,dest/f"{state}-{w}.png",w,h)
        ui.close()

if __name__=="__main__":
    demo(Path(__file__).parent/"preview")


def project_demo(dest):
    import history, projects, catalog
    from unittest.mock import patch
    with tempfile.TemporaryDirectory() as tmp, patch("explorer.subprocess.Popen") as proc:
        proc.return_value.poll.return_value=None
        root = Path(tmp)
        samples(root)
        for folder in ("Proyectos/Atlas","Documentos"):
            projects.toggle(tmp,folder)
        path="Proyectos/Atlas/Plan inicial.md"
        for file in ("Proyectos/Atlas/datos.csv","Proyectos/Atlas/Plan de despliegue.md",path):
            history.snapshot(tmp,catalog.resolve(tmp,file),lambda: False)
        (root/path).write_text("# Proyecto Atlas\n\nEstado: aprobado\n\n## Entrega\n- Revisar la copia\n- Firmar el documento\n")
        ui=Explorer(tmp,initial="--proyectos")
        settle(ui)
        dest.mkdir(exist_ok=True)
        for state, actions in [
            ("projects",()),("new",("desk.new","desk.informe")),("create",("desk.back","desk.project")),
            ("scope",("desk.back","desk.folder:0")),("file",("file:0",)),("edit",("desk.edit",)),
            ("versions",("desk.back","desk.history","desk.global")),
            ("record",("desk.rev:0",)),("changes",("desk.changes",)),("recovered",("desk.back","desk.restore")),
            ("private",("hide",))]:
            for action in actions:
                ui.action_for(action)
                settle(ui)
            if state=="new":
                ui.paste("Resultados de la revisión")
            if state=="create":
                ui.paste("Proyecto Sol")
            print(state,ui.page,ui.notification)
            for w,h in ((732,1036),(930,690),(380,600),(700,320),(340,320)):
                render(ui,dest/f"{state}-{w}.png",w,h)
        ui.close()

if __name__=="__main__":
    project_demo(Path(__file__).parent/"preview")
