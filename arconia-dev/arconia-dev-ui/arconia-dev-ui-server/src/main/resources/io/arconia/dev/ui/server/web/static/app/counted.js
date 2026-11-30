/**
 * A count with its noun, such as "1 row" and "3 rows". The noun is plural unless the count is
 * exactly one.
 */
export function counted(number, thing) {
    return `${number} ${thing}${number === 1 ? '' : 's'}`;
}
