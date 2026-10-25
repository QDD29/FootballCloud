import unittest
from write_wildfly_config import harden_validation
class DatasourceRecoveryTest(unittest.TestCase):
 def test_validation_is_before_use_and_evicts_disconnected_mysql_connections(self):
  s=harden_validation('<root><datasource pool-name="FootballDS"><connection-url>unchanged</connection-url><validation><background-validation>true</background-validation></validation></datasource></root>')
  self.assertIn('<validate-on-match>true</validate-on-match>',s);self.assertIn('<background-validation>false</background-validation>',s);self.assertIn('MySQLExceptionSorter',s);self.assertIn('<connection-url>unchanged</connection-url>',s)
 def test_update_is_idempotent_and_preserves_other_subsystems(self):
  s='<server><subsystem xmlns="urn:example"><datasource pool-name="ExampleDS"/></subsystem><datasource pool-name="FootballDS"><security>private fixture</security></datasource></server>';a=harden_validation(s);self.assertEqual(a,harden_validation(a));self.assertIn('<subsystem xmlns="urn:example"><datasource pool-name="ExampleDS"/></subsystem>',a);self.assertIn('<security>private fixture</security>',a)
 def test_missing_datasource_is_rejected(self):
  with self.assertRaises(ValueError):harden_validation('<server/>')
 def test_duplicate_datasource_is_rejected(self):
  with self.assertRaises(ValueError):harden_validation('<datasource pool-name="FootballDS"></datasource>'*2)
if __name__=='__main__':unittest.main()
