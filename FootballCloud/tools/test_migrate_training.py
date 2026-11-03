import hashlib
import tempfile
import unittest
from pathlib import Path
from migrate_training import validate_migration, migration_decision, validate_target, apply_migration

class MigrationGuardTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.sql = self.root / 'V016__player_training.sql'
        self.sql.write_text('CREATE TABLE x (id INT);', encoding='utf-8')
    def test_only_reviewed_additive_migrations_are_accepted(self):
        digest = validate_migration(self.sql, self.root)
        self.assertEqual(hashlib.sha256(self.sql.read_bytes()).hexdigest(), digest)
        self.sql.write_text('DROP TABLE x;', encoding='utf-8')
        with self.assertRaises(ValueError): validate_migration(self.sql, self.root)
        with self.assertRaises(ValueError): validate_migration(self.sql, self.root / 'another')
    def test_same_checksum_is_skipped_and_changed_checksum_rejected(self):
        self.assertEqual('apply', migration_decision(None, 'abcd'))
        self.assertEqual('skip', migration_decision('abcd', 'abcd'))
        with self.assertRaises(ValueError): migration_decision('old', 'new')
    def test_applies_once_and_rejects_changed_history_before_ddl(self):
        digest=validate_migration(self.sql,self.root)
        calls=[]
        def blank(sql):
            calls.append(sql)
            return '' if sql.startswith('SELECT checksum') else ''
        self.assertEqual('applied',apply_migration(blank,self.sql,self.root))
        self.assertTrue(any('CREATE TABLE x' in sql for sql in calls))
        calls=[]
        def same(sql):
            calls.append(sql)
            return digest if sql.startswith('SELECT checksum') else ''
        self.assertEqual('skipped',apply_migration(same,self.sql,self.root))
        self.assertEqual(1,len(calls))
        calls=[]
        def changed(sql):
            calls.append(sql)
            return 'different'
        with self.assertRaises(ValueError): apply_migration(changed,self.sql,self.root)
        self.assertEqual(1,len(calls))
    def test_environment_mixups_are_rejected(self):
        validate_target('test','football_training_test_20261028123456','football_cloud_jr_integ',None,None)
        with self.assertRaises(ValueError): validate_target('test','football_cloud_jr_integ','football_cloud_jr_integ',None,None)
        with self.assertRaises(ValueError): validate_target('development','football_cloud_jr_integ','football_cloud_jr_integ',None,None)
        with self.assertRaises(ValueError): validate_target('development','football_training_test_20261028123456','football_cloud_jr_integ',self.sql,self.sql)

if __name__ == '__main__': unittest.main()
