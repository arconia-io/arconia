import { html, nothing } from 'lit';
import '@vaadin/icon';
import { ArconiaElement } from './arconia-element.js';
import { breakable } from './breaks.js';
import { iconPath } from './paths.js';

/**
 * The largest number of values of one piece of information that still counts as a few.
 */
const MANY = 3;

/**
 * The length from which a value reads better on its own line, such as a query.
 */
const LONG = 60;

/**
 * Shows pieces of information, each with its label: the information of a card, or the details
 * of a table row.
 * <p>
 * A label can have an icon before it. When only some labels have one, the others keep the
 * same space, so that the labels stay aligned. Code values use a fixed-width font, and
 * several values of one piece of information are laid out side by side.
 * <p>
 * A piece of information can hold mappings instead of values, such as the ports of a
 * container and the ports of this machine they are published to. Each mapping is a chip with
 * the source, toned down, and the target, which is what the developer needs. A mapping to the
 * same value is shown once. When an item has more mappings than it shows at first, a button
 * after the chips shows the others, and then shows fewer again.
 */
class ArconiaInfoList extends ArconiaElement {

    static properties = {
        items: { attribute: false },
        expanded: { state: true },
    };

    constructor() {
        super();
        this.expanded = new Set();
    }

    render() {
        const items = this.items ?? [];
        const icons = items.some((item) => item.icon);
        return html`
            <dl>
                ${items.map((item) => html`
                    <dt title=${item.description ?? nothing}>
                        ${this.renderIcon(item, icons)}${item.label}
                        ${item.description ? html`<span class="visually-hidden">: ${item.description}</span>` : nothing}
                    </dt>
                    ${item.mappings
                        ? html`<dd class="mappings">${this.renderMappings(item)}</dd>`
                        : html`<dd class=${item.code ? 'code' : nothing}>${this.renderValues(item.values)}</dd>`}
                `)}
            </dl>
        `;
    }

    renderIcon(item, icons) {
        if (item.icon) {
            return html`<vaadin-icon src=${iconPath(item.icon)} aria-hidden="true"></vaadin-icon>`;
        }
        return icons ? html`<span class="no-icon"></span>` : nothing;
    }

    renderMappings(item) {
        const shown = item.collapseAfter;
        if (!shown || item.mappings.length <= shown) {
            return item.mappings.map((mapping) => this.renderMapping(mapping));
        }
        const expanded = this.expanded.has(item.label);
        const mappings = expanded ? item.mappings : item.mappings.slice(0, shown);
        return html`
            ${mappings.map((mapping) => this.renderMapping(mapping))}
            <button type="button" class="mapping more" aria-expanded=${expanded} @click=${() => this.toggle(item.label)}>
                ${expanded ? 'Show fewer' : `+${item.mappings.length - shown} more`}
            </button>
        `;
    }

    toggle(label) {
        const expanded = new Set(this.expanded);
        if (!expanded.delete(label)) {
            expanded.add(label);
        }
        this.expanded = expanded;
    }

    renderMapping(mapping) {
        if (mapping.from === mapping.to) {
            return html`<span class="mapping"><span class="to">${mapping.to}</span></span>`;
        }
        return html`
            <span class="mapping">
                <span class="from">${mapping.from}</span>
                <vaadin-icon src=${iconPath('arrow-right')} aria-hidden="true"></vaadin-icon>
                <span class="visually-hidden">to</span>
                <span class="to">${mapping.to}</span>
            </span>
        `;
    }

    /**
     * Several values wrap as whole values, so that a value such as a port mapping is never
     * split over two lines.
     */
    renderValues(values) {
        if (values.length === 1) {
            return breakable(values[0]);
        }
        // More than a few values, or long values, are marked as "many", so that the container
        // can lay them out differently: the details of a row list them one per line.
        return html`<span class=${values.length > MANY || values.some((value) => value.length > LONG) ? 'values many' : 'values'}>${values.map((value) => html`<span>${breakable(value)}</span>`)}</span>`;
    }

}

customElements.define('arconia-info-list', ArconiaInfoList);
