import unittest
from identity_review import corroborate
from publish_player_identities import test_receipt_valid, linked_rows

class IdentityReviewTest(unittest.TestCase):
    def setUp(self):
        self.player = {'id': 248808, 'firstName': 'Aaron', 'lastName': 'Hickey', 'birthdate': '6/10/2002 0:00'}

    def test_title_without_matching_record_is_insufficient(self):
        self.assertFalse(corroborate('GAME:FC26:PLAYER:999', 'Aaron Hickey', '2002-06-10', self.player))

    def test_birthdate_mismatch_requires_review(self):
        self.assertFalse(corroborate('GAME:FC26:PLAYER:248808', 'Aaron Hickey', '2002-06-11', self.player))

    def test_exact_id_name_and_independent_birthdate_match(self):
        self.assertTrue(corroborate('GAME:FC26:PLAYER:248808', 'Aaron Hickey', '2002-06-10', self.player))

    def test_incomplete_or_different_manifest_receipt_does_not_authorize_publication(self):
        self.assertFalse(test_receipt_valid({'target': 'test', 'status': 'PREPARING', 'manifestSha256': 'a'}, 'a'))
        self.assertFalse(test_receipt_valid({'target': 'test', 'status': 'VERIFIED_AND_ACTIVE', 'manifestSha256': 'a'}, 'b'))
        self.assertTrue(test_receipt_valid({'target': 'test', 'status': 'VERIFIED_AND_ACTIVE', 'manifestSha256': 'a'}, 'a'))

    def test_all_linked_pages_are_checked_and_duplicates_rejected(self):
        from urllib.parse import urlsplit, parse_qs
        calls = []
        def read(path):
            page = int(parse_qs(urlsplit(path).query)['page'][0]); calls.append(page)
            return {'total': 230, 'items': [{'id': str(i)} for i in range((page-1)*100, min(page*100,230))]}
        self.assertEqual(len(linked_rows(read, {'releaseId': 'fixed'})), 230)
        self.assertEqual(calls, [1,2,3])
        with self.assertRaises(ValueError):
            linked_rows(lambda path: {'total': 2, 'items': [{'id':'same'},{'id':'same'}]}, {})

if __name__ == '__main__':
    unittest.main()
