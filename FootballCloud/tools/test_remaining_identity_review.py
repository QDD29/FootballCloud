import unittest
from review_remaining_identities import verify_official

class RemainingIdentityTest(unittest.TestCase):
    def setUp(self):
        self.rows = [{'code': 110735, 'first_name': 'Adam', 'second_name': 'Webster', 'birth_date': '1995-01-04'}]

    def test_id_name_and_birth_are_required(self):
        self.assertTrue(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-04', self.rows))
        self.assertFalse(verify_official('REAL:PL:PLAYER:1', 'Adam Webster', '1995-01-04', self.rows))
        self.assertFalse(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-05', self.rows))

    def test_conflicting_official_rows_cannot_be_silently_selected(self):
        rows = self.rows + [dict(self.rows[0], birth_date='1995-01-05')]
        self.assertFalse(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-04', rows))

    def test_common_name_and_missing_birthday(self):
        rows = [dict(self.rows[0], first_name='Adam James', web_name='Adam Webster')]
        self.assertTrue(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-04', rows))
        self.assertFalse(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-04', [dict(rows[0], birth_date=None)]))

    def test_unknown_placeholder_is_not_a_conflicting_date(self):
        self.assertTrue(verify_official('REAL:PL:PLAYER:110735', 'Adam Webster', '1995-01-04',
                        self.rows + [dict(self.rows[0], birth_date='Unknown')]))
