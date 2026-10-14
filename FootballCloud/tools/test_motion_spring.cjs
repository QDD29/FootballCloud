'use strict';

const assert = require('node:assert/strict');
const springApi = require('../football-portal/src/main/webapp/assets/motion-spring.js');

function close(actual, expected, tolerance, label) {
  assert.ok(Math.abs(actual - expected) <= tolerance,
    `${label}: expected ${expected}, got ${actual} (tolerance ${tolerance})`);
}

function trajectory(frameSeconds, frameCount, preset) {
  const spring = springApi.create(0, preset);
  spring.setTarget(640);
  const values = [];
  for (let i = 0; i < frameCount; i += 1) {
    spring.step(frameSeconds);
    values.push(spring.value);
  }
  return { spring, values };
}

for (const preset of ['press', 'navigation', 'modal']) {
  const spring = springApi.create(0, preset).setTarget(800);
  for (let i = 0; i < 240; i += 1) spring.step(1 / 60);
  assert.equal(spring.settled(), true, `${preset} should settle within four seconds`);
  assert.equal(spring.value, 800, `${preset} should snap exactly to its target`);
  assert.equal(spring.velocity, 0, `${preset} should stop with zero velocity`);
}

const sixty = trajectory(1 / 60, 60, 'navigation');
const oneTwenty = trajectory(1 / 120, 120, 'navigation');
close(sixty.spring.value, oneTwenty.spring.value, 1e-8, '60/120Hz final position');
close(sixty.spring.velocity, oneTwenty.spring.velocity, 1e-7, '60/120Hz final velocity');

const retarget = springApi.create(0, 'navigation').setTarget(500);
retarget.step(0.12);
const beforeRetarget = { value: retarget.value, velocity: retarget.velocity };
assert.ok(beforeRetarget.velocity > 0, 'spring should be moving before retarget');
retarget.setTarget(-100);
assert.equal(retarget.value, beforeRetarget.value, 'retarget must not jump position');
assert.equal(retarget.velocity, beforeRetarget.velocity, 'retarget must preserve velocity');
retarget.step(1 / 120);
assert.ok(Math.abs(retarget.value - beforeRetarget.value) < 25, 'retarget step should remain continuous');

const capped = springApi.create(20, 'modal').setTarget(1000);
const ordinary = springApi.create(20, 'modal').setTarget(1000);
capped.step(1000000);
ordinary.step(0.1);
assert.ok(Number.isFinite(capped.value) && Number.isFinite(capped.velocity), 'long pause must remain finite');
close(capped.value, ordinary.value, 1e-9, 'long pause must be capped to 100ms');
assert.ok(capped.value > 20 && capped.value < 1000, 'long pause must advance without overshooting');

const snapped = springApi.create(1, 'press').setTarget(100);
snapped.step(0.08);
snapped.snap(-7);
assert.equal(snapped.value, -7);
assert.equal(snapped.target, -7);
assert.equal(snapped.velocity, 0, 'snap must clear velocity');
assert.equal(snapped.settled(), true);

assert.throws(() => springApi.create(Number.NaN), TypeError);
assert.throws(() => springApi.create(0, 'unknown'), RangeError);
assert.throws(() => springApi.create(0).setTarget(Infinity), TypeError);

const ignoredDelta = springApi.create(15, 'navigation');
ignoredDelta.setTarget(100).step(-1).step(Number.NaN);
assert.equal(ignoredDelta.value, 15, 'invalid deltas must not advance the state');

console.log('motion spring tests passed: convergence, 60/120Hz consistency, velocity-preserving retarget, capped long pause, snap, and input validation');
