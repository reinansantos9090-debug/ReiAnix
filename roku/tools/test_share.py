import tempfile
import json
import threading
import unittest
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError
from http.server import ThreadingHTTPServer
from share import catalog, handler_for, byte_range

class ShareTest(unittest.TestCase):
    def test_ranges(self):
        self.assertEqual(byte_range("bytes=2-4", 10), (2,4,True))
        self.assertEqual(byte_range("bytes=-3", 10), (7,9,True))
        self.assertEqual(byte_range("bytes=8-", 10), (8,9,True))
        with self.assertRaises(ValueError):
            byte_range("bytes=10-", 10)
    def test_generic_parent(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            album = root / "Animes" / "Serie A" / "Season 2"
            album.mkdir(parents=True)
            (album / "Serie A S02E01.mp4").write_bytes(b"x")
            (album.parent / "poster.png").write_bytes(b"poster")
            rows, _ = catalog(root)
            self.assertEqual(rows[0]["title"], "Serie A")
            self.assertTrue(rows[0]["poster"])
            self.assertEqual(rows[0]["seasonFolder"], "Season 2")
    def test_sidecars_and_seasons(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            folder = root / "Anime" / "Season 2"
            folder.mkdir(parents=True)
            (folder / "E02.mp4").write_bytes(b"video")
            (folder / "E02.srt").write_bytes(b"subtitle")
            (folder.parent / "poster.jpg").write_bytes(b"poster")
            (folder.parent / "banner.png").write_bytes(b"banner")
            (root / "not-a-video.txt").write_text("private")
            rows, lookup = catalog(root)
            self.assertEqual(len(rows), 1)
            row = rows[0]
            self.assertEqual(row["title"], "Anime")
            self.assertEqual(row["seasonFolder"], "Season 2")
            self.assertTrue(row["subtitle"])
            self.assertTrue(row["poster"])
            self.assertTrue(row["banner"])
            self.assertEqual(lookup["poster/" + row["id"]].read_bytes(), b"poster")
            server = ThreadingHTTPServer(("127.0.0.1", 0), handler_for(root, "secret", rows, lookup))
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                base = f"http://127.0.0.1:{server.server_port}/secret"
                with urlopen(base + "/subtitle/" + row["id"] + ".srt") as response:
                    self.assertEqual(response.read(), b"subtitle")
                with urlopen(base + "/poster/" + row["id"]) as response:
                    self.assertEqual(response.headers["Content-Type"], "image/jpeg")
                    self.assertEqual(response.read(), b"poster")
                with self.assertRaises(HTTPError) as error:
                    urlopen(base + "/media/poster/" + row["id"] + "/fake")
                self.assertEqual(error.exception.code, 404)
            finally:
                server.shutdown()
                server.server_close()
                thread.join()

    def test_backup_opt_in_and_token(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory) / "anime"
            root.mkdir()
            backup = Path(directory) / "backup"
            backup.mkdir()
            server = ThreadingHTTPServer(("127.0.0.1", 0), handler_for(root, "secret", [], {}, backup))
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                base = f"http://127.0.0.1:{server.server_port}"
                body = json.dumps({"format": "reianix-roku", "version": 1, "state": {"favorites": {"a": True}, "base": "secret"}}).encode()
                with self.assertRaises(HTTPError) as error:
                    urlopen(Request(base + "/wrong/backup", data=body, method="POST"))
                self.assertEqual(error.exception.code, 404)
                with urlopen(Request(base + "/secret/backup", data=body, method="POST")) as response:
                    self.assertEqual(response.status, 200)
                with urlopen(base + "/secret/backup") as response:
                    restored = json.load(response)
                self.assertEqual(restored["state"], {"favorites": {"a": True}})
                self.assertTrue((backup / "ReiAnix-TV-backup.json").exists())
            finally:
                server.shutdown()
                server.server_close()
                thread.join()
    def test_http_and_scope(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "Anime").mkdir()
            (root / "Anime" / "Ep 1.mp4").write_bytes(b"0123456789")
            (root / "private.txt").write_text("secret")
            entries, lookup = catalog(root)
            self.assertEqual(len(entries), 1)
            self.assertEqual(entries[0]["title"], "Anime")
            server = ThreadingHTTPServer(("127.0.0.1", 0), handler_for(root, "test-token", entries, lookup))
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                base = f"http://127.0.0.1:{server.server_port}"
                url = base + "/test-token/media/" + entries[0]["id"]
                with urlopen(Request(url, headers={"Range": "bytes=2-4"})) as result:
                    self.assertEqual(result.status, 206)
                    self.assertEqual(result.read(), b"234")
                with self.assertRaises(HTTPError) as error:
                    urlopen(base + "/wrong/catalog")
                self.assertEqual(error.exception.code, 404)
                with self.assertRaises(HTTPError) as error:
                    urlopen(base + "/test-token/media/../private.txt")
                self.assertEqual(error.exception.code, 404)
            finally:
                server.shutdown()
                server.server_close()
                thread.join()

if __name__ == "__main__":
    unittest.main()
