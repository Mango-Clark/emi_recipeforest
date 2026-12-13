"""Regression checks for interrupted platform uploads and retries."""

import importlib.util
import unittest
from copy import deepcopy
from pathlib import Path
from unittest.mock import Mock, patch

spec = importlib.util.spec_from_file_location("publish_release", Path(__file__).with_name("publish-release.py"))
publisher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(publisher)


class RegistrationTest(unittest.TestCase):
    def setUp(self):
        self.jar = Path("emi_recipeforest-0.1.0+1.21.1+fabric.jar")
        self.state = {"receipts": {"modrinth": {}, "curseforge": {}}}
        self.saved = []
        save = patch.object(publisher, "save_state", side_effect=lambda _, __, state: self.saved.append(deepcopy(state)))
        save.start()
        self.addCleanup(save.stop)

    def register(self, platform, upload):
        publisher.register(platform, self.jar, "releases/1", "Changelog", self.state, True, upload)

    def test_retry_after_second_platform_rejects_credentials(self):
        modrinth_upload = Mock(return_value="Version1")
        self.register("modrinth", modrinth_upload)
        curseforge_upload = Mock(side_effect=[publisher.FailedRequest("https://example.test", 403), 42])
        with self.assertRaisesRegex(publisher.PublishError, "HTTP 403"):
            self.register("curseforge", curseforge_upload)
        self.assertEqual(self.saved[-1]["receipts"], {"modrinth": {self.jar.name: "Version1"}, "curseforge": {}})

        self.state = deepcopy(self.saved[-1])
        self.register("modrinth", modrinth_upload)
        self.register("curseforge", curseforge_upload)
        modrinth_upload.assert_called_once_with()
        self.assertEqual(curseforge_upload.call_count, 2)
        self.assertEqual(self.saved[-1]["receipts"], {
            "modrinth": {self.jar.name: "Version1"}, "curseforge": {self.jar.name: "42"},
        })

    def test_pending_upload_is_saved_before_post_and_blocks_resend(self):
        def upload_with_lost_response():
            self.assertEqual(self.saved[-1]["receipts"]["curseforge"], {self.jar.name: None})
            raise publisher.PublishError("Missing response")

        with self.assertRaisesRegex(publisher.PublishError, "Missing response"):
            self.register("curseforge", upload_with_lost_response)
        self.state = deepcopy(self.saved[-1])
        upload = Mock()
        with self.assertRaisesRegex(publisher.PublishError, "unknown upload"):
            self.register("curseforge", upload)
        upload.assert_not_called()


if __name__ == "__main__":
    unittest.main()
