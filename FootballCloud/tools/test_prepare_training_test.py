import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from prepare_training_test import validate_config, validate_unused_targets, bootstrap_schema, validate_test_grants


class IsolationGuardTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.admin = self.root / 'admin.ini'
        self.admin.write_text('[client]\nuser=test-admin\n', encoding='utf-8')
        self.config = dict(host='127.0.0.1', mysql_port=3308,
            schema='football_training_test_20261028123456', user='fc_train_20261028123456',
            admin_file=self.admin, test_root=self.root / 'training-test', allowed_root=self.root,
            wildfly_http=18090, wildfly_management=19991, portal_port=18098,
            dev_schema='football_cloud_jr_integ', dev_user='football_jr_int',
            dev_ports={18088, 18080, 19990})

    def check(self, **changes):
        values = dict(self.config, **changes)
        return validate_config(**values)

    def test_valid_isolated_configuration_passes(self):
        with patch('prepare_training_test.port_available', return_value=True):
            self.check()

    def test_nonlocal_or_development_targets_are_rejected(self):
        with patch('prepare_training_test.port_available', return_value=True):
            for changes in ({'host': 'localhost'}, {'host': '192.168.1.1'},
                            {'schema': 'football_cloud_jr_integ'}, {'user': 'football_jr_int'},
                            {'portal_port': 18088}, {'wildfly_http': 18098}):
                with self.subTest(changes=changes), self.assertRaises(ValueError):
                    self.check(**changes)

    def test_missing_credentials_and_path_escape_are_rejected(self):
        with patch('prepare_training_test.port_available', return_value=True):
            for changes in ({'admin_file': self.root / 'missing.ini'},
                            {'test_root': self.root.parent / 'outside'},
                            {'admin_file': self.root.parent / 'outside.ini'}):
                with self.subTest(changes=changes), self.assertRaises(ValueError):
                    self.check(**changes)

    def test_existing_target_directory_and_occupied_ports_are_rejected(self):
        (self.root / 'training-test').mkdir()
        with patch('prepare_training_test.port_available', return_value=True):
            with self.assertRaises(ValueError):
                self.check()
        with patch('prepare_training_test.port_available', return_value=False):
            with self.assertRaises(ValueError):
                self.check(test_root=self.root / 'new')

    def test_existing_schema_or_user_is_rejected_before_any_creation(self):
        for schema_exists, user_exists in ((True, False), (False, True), (True, True)):
            with self.subTest(schema_exists=schema_exists, user_exists=user_exists), self.assertRaises(ValueError):
                validate_unused_targets(schema_exists, user_exists)
        validate_unused_targets(False, False)
    def test_bootstrap_requires_new_schema_and_user_before_any_write(self):
        calls=[]
        def existing(sql, schema=None):
            calls.append((sql,schema))
            return '1' if 'information_schema.SCHEMATA' in sql else '0'
        with self.assertRaises(ValueError):
            bootstrap_schema(existing,self.config['schema'],self.config['user'],'abc',[])
        self.assertFalse(any('CREATE ' in sql for sql,_ in calls))

    def test_bootstrap_creates_scoped_account_and_runs_migrations_in_test_schema(self):
        calls=[]
        def execute(sql,schema=None):
            calls.append((sql,schema))
            if 'information_schema.SCHEMATA' in sql or 'mysql.user' in sql:return '0'
            return ''
        migrations=[]
        for index in (1,2):
            path=self.root / ('V%03d__example.sql' % index)
            path.write_text('CREATE TABLE example%d (id INT);' % index, encoding='utf-8')
            migrations.append(path)
        bootstrap_schema(execute,self.config['schema'],self.config['user'],'abc123',migrations)
        writes=[(sql,schema) for sql,schema in calls if 'CREATE TABLE example' in sql]
        self.assertEqual(2,len(writes))
        self.assertTrue(all(schema==self.config['schema'] for _,schema in writes))
        grant=next(sql for sql,_ in calls if sql.startswith('GRANT '))
        self.assertIn('`'+self.config['schema']+'`.*',grant)
        self.assertNotIn(self.config['dev_schema'],grant)
    def test_test_account_grants_are_limited_to_its_schema(self):
        schema=self.config['schema']
        validate_test_grants(["GRANT USAGE ON *.* TO 'u'@'127.0.0.1'", "GRANT SELECT, INSERT ON `"+schema+"`.* TO 'u'@'127.0.0.1'"],schema)
        with self.assertRaises(ValueError):
            validate_test_grants(["GRANT ALL PRIVILEGES ON *.* TO 'u'@'127.0.0.1'"],schema)
        with self.assertRaises(ValueError):
            validate_test_grants(["GRANT SELECT ON `"+self.config['dev_schema']+"`.* TO 'u'@'127.0.0.1'"],schema)
    def test_names_and_ports_are_strict(self):
        with patch('prepare_training_test.port_available', return_value=True):
            for changes in ({'schema': 'football_training_test_wrong'},
                            {'user': 'fc_train_wrong'}, {'mysql_port': 0},
                            {'portal_port': 70000}):
                with self.subTest(changes=changes), self.assertRaises(ValueError):
                    self.check(**changes)


if __name__ == '__main__':
    unittest.main()
