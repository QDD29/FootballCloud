const assert = require('node:assert/strict');
const { fixture } = require('./test_agent_recovery_ui.cjs');
const f = fixture();
for (const view of ['home', 'simulation', 'training', 'real', 'personal', 'analytics', 'players', 'users', 'admin', 'tactics', 'injury', 'game', 'simulation']) {
  f.t.root.hidden = false;
  f.emit('fc:navigate', { detail: { view } });
  assert.equal(f.t.launcher.hidden, view !== 'simulation', `trade launcher scope in ${view}`);
  assert.equal(f.t.root.hidden, true, `navigation closes the panel in ${view}`);
}
console.log('PASS trade launcher stays in the market and navigation closes its panel');
