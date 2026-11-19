(() => {
  'use strict';

  function formatMoney(value, {
    missing, prefix = '£', locale = 'en-GB', minimumFractionDigits = 0,
    trimEmpty = false, allowNonFinite = false
  } = {}) {
    if (value == null || value === '' || (trimEmpty && String(value).trim() === '')) return missing;
    const number = Number(value);
    if (!allowNonFinite && !Number.isFinite(number)) return missing;
    return prefix + number.toLocaleString(locale, { minimumFractionDigits, maximumFractionDigits: 2 });
  }

  if (typeof module === 'object' && module.exports) module.exports = formatMoney;
  else window.fcFormatMoney = formatMoney;
})();
