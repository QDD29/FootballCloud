import unittest
import verify_workspace_redesign as acceptance


class WorkspaceAcceptancePagesTest(unittest.TestCase):
    def test_identity_sample_may_be_beyond_first_page(self):
        load = getattr(acceptance, 'profile_pages', None)
        self.assertIsNotNone(load)
        pages = {1: {'items': [{'id': 'a'}], 'total': 2},
                 2: {'items': [{'id': 'b', 'source': 'GAME'}], 'total': 2}}
        self.assertEqual([r['id'] for r in load(pages.__getitem__)], ['a', 'b'])

    def test_incomplete_or_duplicate_pages_cannot_count_as_acceptance(self):
        load = getattr(acceptance, 'profile_pages', None)
        self.assertIsNotNone(load)
        for last in ([], [{'id': 'a'}]):
            pages = {1: {'items': [{'id': 'a'}], 'total': 2},
                     2: {'items': last, 'total': 2}}
            with self.assertRaises(AssertionError):
                load(pages.__getitem__)


if __name__ == '__main__':
    unittest.main()
