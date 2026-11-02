'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const source = fs.readFileSync(path.join(__dirname, '../football-portal/src/main/webapp/assets/app.js'), 'utf8');
function element(dataset = {}) {
  return { dataset, hidden: false, attributes: {}, classList: { toggle() {} }, getClientRects: () => [1],
    setAttribute(name, value) { this.attributes[name] = value; }, removeAttribute(name) { delete this.attributes[name]; } };
}
const ids = new Map();
const $ = id => { if (!ids.has(id)) ids.set(id, element()); return ids.get(id); };
const realMode = element({ playerMode: 'real' }), gameMode = element({ playerMode: 'game' });
$('#player-mode-tabs').querySelectorAll = () => [realMode, gameMode];
const playersLink = element({ viewTarget: 'real', nav: 'players' });
const workspaceLink = element({ viewTarget: 'personal', nav: 'workspace' });
const links = [playersLink, workspaceLink, realMode, gameMode];
const events = [];
const context = { $, closeUserMenu() {}, document: { querySelectorAll: () => links, documentElement: { dataset: {} } },
  location: { hash: '' }, history: { replaceState() {} }, window: { dispatchEvent: e => events.push(e.detail), scrollTo() {} },
  CustomEvent: function(name, options) { this.detail = options.detail; } };
vm.createContext(context);
vm.runInContext(source.slice(source.indexOf('  const viewElements ='), source.indexOf('  window.fcApp =')), context);
context.navigate('home', 'home'); assert.equal($('#home-view').hidden,false);
context.navigate('game', 'game');
assert.equal($('#players-view').hidden, false); assert.equal($('#game-view').hidden, true);
assert.equal($('#player-mode-tabs').hidden, true); assert.equal(playersLink.attributes['aria-current'], 'page');
context.navigate('real', 'players', 'players'); assert.equal($('#players-view').hidden, false);
context.navigate('game','game-comparison'); assert.equal($('#game-view').hidden,false); assert.equal($('#players-view').hidden,true);
context.navigate('training', 'training');
assert.equal($('#training-view').hidden, false); assert.equal($('#personal-view').hidden, true);
assert.equal($('#player-mode-tabs').hidden, true); assert.equal(workspaceLink.attributes['aria-current'], 'page');
assert.equal(events.at(-1).view, 'training');
context.navigate('personal', 'workspace');
assert.equal($('#training-view').hidden, true); assert.equal($('#personal-view').hidden, false);
console.log('PASS: shared player entry, REAL/GAME tab state, standalone training navigation and return');
