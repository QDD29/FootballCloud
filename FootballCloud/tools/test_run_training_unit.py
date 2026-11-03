import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

HERE = Path(__file__).resolve().parent
SCRIPT = HERE / 'run_training_unit.ps1'


class TrainingUnitWrapperTest(unittest.TestCase):
    def test_runs_selected_tests_using_e_drive_cache_and_temp(self):
        with tempfile.TemporaryDirectory(dir=os.environ['TEMP']) as directory:
            root = Path(directory)
            project = root / 'project'
            environment = root / 'environment'
            maven = root / 'maven'
            for path in (project / '.local', environment / 'temp', environment / 'runtime' / 'maven-repository', maven / 'bin'):
                path.mkdir(parents=True)
            (project / 'pom.xml').write_text('<project/>')
            (environment / 'maven-settings.xml').write_text('<settings/>')
            marker = root / 'invocation.txt'
            (maven / 'bin' / 'mvn.cmd').write_text('@echo off\r\necho %TEMP%> "%TRAINING_TEST_MARKER%"\r\necho %MAVEN_OPTS%>> "%TRAINING_TEST_MARKER%"\r\necho %*>> "%TRAINING_TEST_MARKER%"\r\n', encoding='ascii')
            config = {'java': str(root / 'java'), 'maven': str(maven), 'mavenRepository': str(environment / 'runtime' / 'maven-repository'), 'gameZip': str(root / 'game.zip'), 'realDirectory': str(root / 'real')}
            (project / '.local' / 'runtime.json').write_text(json.dumps(config), encoding='utf-8')
            env = dict(os.environ, TRAINING_TEST_MARKER=str(marker))
            result = subprocess.run(['powershell', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', str(SCRIPT), '-Module', 'football-domain', '-Tests', 'PasswordsTest', '-ProjectRoot', str(project), '-EnvironmentRoot', str(environment)], env=env, capture_output=True, text=True, encoding='utf-8', errors='replace')
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            invocation = marker.read_text(encoding='utf-8', errors='replace')
            self.assertIn(str(environment / 'temp'), invocation)
            self.assertIn('-Djava.io.tmpdir=', invocation)
            self.assertIn(str(environment / 'runtime' / 'maven-repository'), invocation)
            self.assertIn('-Dtest=PasswordsTest', invocation)
            self.assertIn('-Dsurefire.failIfNoSpecifiedTests=false', invocation)
            self.assertIn('-o', invocation)


if __name__ == '__main__':
    unittest.main()
