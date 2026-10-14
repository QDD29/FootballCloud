/* Small dependency-free spring integrator for browser UI motion. */
(function (root, factory) {
  'use strict';

  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  if (root) root.fcSpring = api;
}(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  const MAX_STEP = 1 / 240;
  const MAX_DELTA = 0.1;
  const POSITION_RELATIVE_EPSILON = 1e-4;
  const VELOCITY_RELATIVE_EPSILON = 1e-3;
  const MIN_SCALE = 1;

  const PRESETS = Object.freeze({
    press: Object.freeze({ frequency: 36, dampingRatio: 1.0 }),
    navigation: Object.freeze({ frequency: 18, dampingRatio: 1.02 }),
    modal: Object.freeze({ frequency: 24, dampingRatio: 1.0 })
  });

  function finiteNumber(value, label) {
    if (typeof value !== 'number' || !Number.isFinite(value)) {
      throw new TypeError(label + ' must be a finite number');
    }
    return value;
  }

  function create(initial, preset) {
    let value = finiteNumber(initial, 'initial');
    let velocity = 0;
    let target = value;
    let scale = Math.max(MIN_SCALE, Math.abs(value));
    const config = PRESETS[preset || 'navigation'];
    if (!config) throw new RangeError('unknown spring preset: ' + preset);

    function positionTolerance() {
      return Math.max(1e-4, scale * POSITION_RELATIVE_EPSILON);
    }

    function velocityTolerance() {
      return Math.max(1e-3, scale * VELOCITY_RELATIVE_EPSILON);
    }

    function isSettled() {
      return Math.abs(target - value) <= positionTolerance()
        && Math.abs(velocity) <= velocityTolerance();
    }

    function snapToTarget() {
      value = target;
      velocity = 0;
    }

    // Exact solution of the damped spring ODE over one small constant-target
    // interval. Presets are critical or very slightly overdamped.
    function advance(dt) {
      const omega = config.frequency;
      const zeta = config.dampingRatio;
      const displacement = value - target;

      if (zeta < 1 - 1e-6) {
        const alpha = zeta * omega;
        const dampedFrequency = omega * Math.sqrt(1 - zeta * zeta);
        const a = displacement;
        const b = (velocity + alpha * displacement) / dampedFrequency;
        const angle = dampedFrequency * dt;
        const cosine = Math.cos(angle);
        const sine = Math.sin(angle);
        const envelope = Math.exp(-alpha * dt);
        value = target + envelope * (a * cosine + b * sine);
        velocity = envelope * ((-alpha * a + dampedFrequency * b) * cosine
          + (-alpha * b - dampedFrequency * a) * sine);
        return;
      }

      if (Math.abs(zeta - 1) <= 1e-6) {
        const c = velocity + omega * displacement;
        const envelope = Math.exp(-omega * dt);
        value = target + envelope * (displacement + c * dt);
        velocity = envelope * (velocity - omega * c * dt);
        return;
      }

      const root = Math.sqrt(zeta * zeta - 1);
      const r1 = -omega * (zeta - root);
      const r2 = -omega * (zeta + root);
      const a = (velocity - r2 * displacement) / (r1 - r2);
      const b = displacement - a;
      const e1 = Math.exp(r1 * dt);
      const e2 = Math.exp(r2 * dt);
      value = target + a * e1 + b * e2;
      velocity = a * r1 * e1 + b * r2 * e2;
    }

    const spring = {
      get value() { return value; },
      get velocity() { return velocity; },
      get target() { return target; },

      setTarget(nextTarget) {
        target = finiteNumber(nextTarget, 'target');
        scale = Math.max(MIN_SCALE, Math.abs(value), Math.abs(target));
        return spring;
      },

      step(deltaSeconds) {
        if (typeof deltaSeconds !== 'number' || !Number.isFinite(deltaSeconds) || deltaSeconds <= 0) {
          if (isSettled()) snapToTarget();
          return spring;
        }

        if (isSettled()) {
          snapToTarget();
          return spring;
        }

        let remaining = Math.min(deltaSeconds, MAX_DELTA);
        while (remaining > 0) {
          const dt = Math.min(remaining, MAX_STEP);
          advance(dt);
          remaining -= dt;
          if (!Number.isFinite(value) || !Number.isFinite(velocity)) {
            snapToTarget();
            break;
          }
        }

        scale = Math.max(scale, Math.abs(value), Math.abs(target));
        if (isSettled()) snapToTarget();
        return spring;
      },

      settled() {
        return isSettled();
      },

      snap(nextValue) {
        value = finiteNumber(nextValue, 'value');
        target = value;
        velocity = 0;
        scale = Math.max(MIN_SCALE, Math.abs(value));
        return spring;
      }
    };

    return spring;
  }

  return Object.freeze({ create });
}));
