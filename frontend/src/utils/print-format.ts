export function escapeHtml(value: unknown) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

const DIGITS = '零壹贰叁肆伍陆柒捌玖';
const SMALL_UNITS = ['', '拾', '佰', '仟'];
const BIG_UNITS = ['', '万', '亿', '兆'];

function sectionToChinese(section: number) {
  let text = '';
  let zero = false;
  for (let pos = 0; pos < 4; pos++) {
    const digit = Math.floor(section / 10 ** pos) % 10;
    if (digit === 0) {
      if (text && !zero) zero = true;
    } else {
      text = DIGITS[digit] + SMALL_UNITS[pos] + (zero ? '零' : '') + text;
      zero = false;
    }
  }
  return text;
}

export function moneyToChinese(value: number | string | null | undefined) {
  const amount = Number(value || 0);
  if (!Number.isFinite(amount)) return '';
  if (amount === 0) return '零元整';
  const negative = amount < 0;
  const abs = Math.abs(amount);
  let integer = Math.floor(abs);
  const cents = Math.round((abs - integer) * 100);
  const jiao = Math.floor(cents / 10);
  const fen = cents % 10;

  let integerText = '';
  let sectionIndex = 0;
  let needZero = false;
  while (integer > 0) {
    const section = integer % 10000;
    if (section > 0) {
      const part = sectionToChinese(section);
      integerText = part + BIG_UNITS[sectionIndex] + (needZero ? '零' : '') + integerText;
      needZero = section < 1000;
    } else if (integerText) {
      needZero = true;
    }
    integer = Math.floor(integer / 10000);
    sectionIndex++;
  }

  let decimalText = '';
  if (jiao === 0 && fen === 0) {
    decimalText = '整';
  } else {
    if (jiao > 0) decimalText += `${DIGITS[jiao]}角`;
    else if (fen > 0) decimalText += '零';
    if (fen > 0) decimalText += `${DIGITS[fen]}分`;
  }
  return `${(negative ? '负' : '') + integerText}元${decimalText}`;
}

export function numberText(value: number | null | undefined, precision = 2) {
  const number = Number(value || 0);
  if (!Number.isFinite(number)) return '';
  return number.toFixed(precision).replace(/\.?0+$/, '');
}

export interface PrintableItem {
  lineNo?: number;
  productName?: string | null;
  spec?: string | null;
  unit?: string | null;
  quantity?: number | null;
  unitPrice?: number | null;
  amount?: number | null;
  remark?: string | null;
}

export function contractItemsHtml(items: PrintableItem[]) {
  return items
    .map(
      item => `<tr>
<td>${escapeHtml(item.productName)}</td>
<td>${escapeHtml(item.spec)}</td>
<td style="text-align:center">${escapeHtml(item.unit)}</td>
<td style="text-align:right">${numberText(item.quantity, 4)}</td>
<td style="text-align:right">${numberText(item.unitPrice, 2)}</td>
<td style="text-align:right">${numberText(item.amount, 2)}</td>
<td>${escapeHtml(item.remark)}</td>
</tr>`
    )
    .join('');
}

export function quotationItemsHtml(items: PrintableItem[], minRows = 4) {
  const rows = items.map(
    (item, index) => `<tr>
<td style="text-align:center">${index + 1}</td>
<td>${escapeHtml(item.productName)}${item.spec ? `（${escapeHtml(item.spec)}）` : ''}</td>
<td style="text-align:center">${escapeHtml(item.unit)}</td>
<td style="text-align:right">${numberText(item.quantity, 2)}</td>
<td style="text-align:right">${numberText(item.unitPrice, 2)}</td>
<td style="text-align:right">${numberText(item.amount, 2)}</td>
<td>${escapeHtml(item.remark)}</td>
</tr>`
  );
  for (let index = items.length; index < minRows; index++) {
    rows.push(
      `<tr><td style="text-align:center">${index + 1}</td><td></td><td></td><td></td><td></td><td></td><td></td></tr>`
    );
  }
  return rows.join('');
}
