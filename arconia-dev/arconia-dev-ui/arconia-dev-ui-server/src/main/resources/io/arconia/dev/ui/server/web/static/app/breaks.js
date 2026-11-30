import { html } from 'lit';

/**
 * A name with line break opportunities for when it doesn't fit on one line: after each dot,
 * and before each capital letter that starts a word, as in the name of a class or of a bean.
 * Without them, a long name is broken wherever the line ends, in the middle of a word.
 * Nothing is added to the name itself, so it is copied exactly as written.
 */
export function breakable(name) {
    return name.split(/(?<=\.)|(?<=[a-z0-9])(?=[A-Z])/).map((part, position) => (position ? html`<wbr>${part}` : part));
}
