# SPDX-License-Identifier: GPL-3.0-or-later
"""Run the production painter, hit testing and commands without an X server."""
import tempfile
import unittest
from dataclasses import replace
from pathlib import Path
from unittest.mock import Mock, patch

import catalog
import demo
import history
import projects
import window
from explorer import Explorer


class Screens(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.image = Path(tmp.name)/"out.png"
        self.root = Path(tmp.name)/"home"
        self.root.mkdir()
        self.home = str(self.root)
        (self.root/"Entrada.md").write_text("Documento de prueba\n")
        self.ui = Explorer(self.home)
        self.addCleanup(self.ui.close)
        demo.settle(self.ui)

    def paint(self, width, height):
        demo.render(self.ui, self.image, width, height)
        self.assertTrue(self.ui.hits)
        for key,x,y,w,h in self.ui.hits:
            with self.subTest(key=key, page=self.ui.page, width=width):
                self.assertGreater(min(w,h), 0)
                self.assertGreaterEqual(min(x,y), 0)
                self.assertLessEqual((x+w)*self.ui.zoom,width+0.01)
                self.assertLessEqual((y+h)*self.ui.zoom,height+0.01)

    def tap(self, target):
        u = self.ui
        hit = next((h for h in u.hits if h[0] == target), None)
        self.assertIsNotNone(hit, (target, u.hits))
        _,x,y,w,h = hit
        xy = (round((x+w/2)*u.zoom), round((y+h/2)*u.zoom))
        self.assertEqual(u.target(xy[0]/u.zoom,xy[1]/u.zoom), target)
        for action in ("down","up"):
            u.pointer(action,*xy)
        demo.settle(u)

    def test_scaled_touch_roundtrip_and_rotation(self):
        for size in ((340,320),(380,600),(732,1036),(930,690),(700,320)):
            self.paint(*size)
            self.tap("hide")
            self.paint(*size)
            self.assertEqual([x[0] for x in self.ui.hits],["unhide"])
            self.tap("unhide")
            self.paint(*size)
            self.tap("desk.home")
            self.paint(*size)
            self.tap("desk.project")
            self.paint(*size)
            self.tap("desk.back")
            self.paint(*size)
            self.tap("desk.all")
        for size,key in (((340,320),"file:0"),((732,1036),"desk.save"),
                         ((700,320),"desk.confirm"),((380,600),"desk.check"),
                         ((930,690),"desk.restore"),((340,320),"desk.back")):
            self.paint(*size)
            self.tap(key)
        self.assertEqual(self.ui.page,"list")
        self.assertEqual((self.root/"Recuperado-Entrada.md").read_text(),"Documento de prueba\n")
        self.assertEqual((self.root/"Entrada.md").read_text(),"Documento de prueba\n")

    def test_empty_project_folders_have_valid_destinations(self):
        projects.new_project(self.home,"Curso")
        (self.root/"Oculta").symlink_to(self.root/"Curso")
        (self.root/".privada").mkdir()
        self.ui.desk.home(refresh=True)
        demo.settle(self.ui)
        folders = self.ui.desk.folders
        self.assertNotIn(".privada", folders)
        self.assertNotIn("Oculta", folders)
        for name in ("Documentos","Recursos","Entregas"):
            self.assertIn("Curso/"+name, folders)
        self.ui.desk.scroll(0, folders.index("Curso/Documentos"))
        self.paint(380,600)
        self.tap("desk.new")
        self.paint(340,320)
        self.tap("desk.tareas")
        self.ui.paste("Agenda")
        with patch("explorer.subprocess.Popen") as proc:
            proc.return_value.poll.return_value=None
            self.paint(340,320)
            self.tap("desk.submit")
            proc.assert_called_once()
        self.assertTrue((self.root/"Curso/Documentos/Agenda.md").is_file())

    def test_reject_stale_snapshot_descriptions(self):
        stop = lambda: False
        rev = history.snapshot(self.home,catalog.resolve(self.home,"Entrada.md"),stop)
        for operation in (history.check, history.compare, history.restore):
            for expected in (replace(rev,path="distinto.txt"),replace(rev,sha256="0"*64)):
                with self.assertRaises(ValueError):
                    operation(self.home,rev.token,stop,expected=expected)
        self.assertFalse(list(self.root.glob("Recuperado*")))

    def test_holding_f8_never_reveals_covered_content(self):
        widget = window._Window(self.ui,Mock(),Mock(),1)
        widget.win = 25
        def send(tag, t):
            e = window._Event()
            e.base.type, e.base.window = tag, 25
            e.input.code, e.input.time = 77,t
            widget.handle(e)
        with patch.object(window,"_key",return_value=("F8","",False,False)):
            send(2,1)
            for i in range(2,20):
                if i%2:
                    send(3,i)
                send(2,i)
                self.assertTrue(self.ui.hidden)
            send(3,20)
            send(2,100)
            self.assertFalse(self.ui.hidden)
