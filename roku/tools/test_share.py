import tempfile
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
