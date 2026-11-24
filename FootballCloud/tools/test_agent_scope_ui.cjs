const assert = require('node:assert/strict');
const { fixture } = require('./test_agent_recovery_ui.cjs');
const f = fixture();
for (const view of ['simulation', 'training', 'real', 'personal', 'analytics', 'players']) {
  f.t.root.hidden = false;
  f.emit('fc:navigate', { detail: { view } });
  assert.equal(f.t.launcher.hidden, false, `launcher available in ${view}`);
  assert.equal(f.t.root.hidden, true, `navigation closes the panel in ${view}`);
}
console.log('PASS global trade launcher remains available and navigation closes its panel');
