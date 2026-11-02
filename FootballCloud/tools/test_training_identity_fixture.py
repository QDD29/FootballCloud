import unittest
import verify_training


class IdentityFixtureVersionTest(unittest.TestCase):
    def test_historical_versions_do_not_make_current_pair_ambiguous(self):
        check = getattr(verify_training, 'validate_identity_fixture', None)
        self.assertIsNotNone(check, 'HTTP fixture validation must use the selected mapping version')
        rows = [('old', 'CONFIRMED', 'game', 'real'), ('current', 'CONFIRMED', 'game', 'real')]
        self.assertTrue(check(rows, 'current', 'game', 'real'))
        self.assertFalse(check(rows[:1], 'current', 'game', 'real'))

    def test_conflicts_and_unconfirmed_current_rows_still_fail(self):
        check = getattr(verify_training, 'validate_identity_fixture', None)
        self.assertIsNotNone(check)
        for rows in ([('current', 'CONFIRMED', 'game', 'other')],
                     [('current', 'CANDIDATE', 'game', 'real')],
                     [('current', 'CONFIRMED', 'game', 'real'), ('current', 'CONFIRMED', 'other', 'real')]):
            with self.assertRaisesRegex(AssertionError, 'ambiguous'):
                check(rows, 'current', 'game', 'real')


if __name__ == '__main__':
    unittest.main()
