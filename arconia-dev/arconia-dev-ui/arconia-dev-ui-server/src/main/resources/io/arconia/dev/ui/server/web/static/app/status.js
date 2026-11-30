import { html, nothing } from 'lit';
import '@vaadin/badge';

/**
 * The status levels that have their own color, and the word that describes each one.
 */
const STATUS_LEVELS = { success: 'OK', warning: 'warning', error: 'error' };

/**
 * A status as a badge: a word or two in the color of its level. The level is one of the badge
 * variants, except for the neutral level, which uses the neutral accent color of the theme.
 * The meaning of the color is also added in words for assistive technologies, because the
 * text of a status, such as "Exited", doesn't always make clear whether it is a problem.
 */
export function statusBadge(status) {
    const level = STATUS_LEVELS[status.level];
    return html`
        <vaadin-badge class=${level ? nothing : 'aura-accent-neutral'} theme=${level ? status.level : nothing}>
            ${status.text}${level ? html`<span class="visually-hidden">, ${level}</span>` : nothing}
        </vaadin-badge>
    `;
}
