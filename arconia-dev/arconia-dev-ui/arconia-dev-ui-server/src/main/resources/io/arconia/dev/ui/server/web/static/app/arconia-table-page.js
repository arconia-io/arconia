import { html, nothing } from 'lit';
import { live } from 'lit/directives/live.js';
import { ArconiaElement } from './arconia-element.js';
import { copyText } from './clipboard.js';
import { counted } from './counted.js';
import { post } from './api.js';
import { tell } from './notice.js';
import { statusBadge } from './status.js';
import '@vaadin/button';
import '@vaadin/grid';
import '@vaadin/badge';
import '@vaadin/grid/vaadin-grid-sort-column.js';
import { columnBodyRenderer, columnHeaderRenderer, gridRowDetailsRenderer } from '@vaadin/grid/lit.js';
import '@vaadin/icon';
import '@vaadin/select';
import '@vaadin/text-field';
import './arconia-info-list.js';
import { breakable } from './breaks.js';
import { FILTER_PARAMETER, iconPath } from './paths.js';

/**
 * The value of the "any group" choice. The select treats an item without a value as an item
 * whose value is its label, so this choice needs its own value, one that no group can have
 * as its name.
 */
const ANY_GROUP = '\u0000';

/**
 * How the columns share the width of the table. Most of it goes to the first column, which
 * holds the subject of a row, and to the second, which usually holds its value. A later
 * column gets a small share, enough for a word or two, and a larger share when its texts are
 * typically longer, such as class names. "Typical" is the length that nine rows out of ten
 * stay within, counting rows without a text. That way a column that is empty in most rows, or
 * that has a few long texts among short ones, doesn't take space from the others. A column
 * that only holds statuses, badges or buttons takes only the space they need and is not
 * counted.
 */
const COLUMN_GROWTH = [4, 3];

const USUAL_SHARE = 0.9;

const LATER_COLUMN_TEXT = 10;

const LATER_COLUMN_GROWTH = 3;

/**
 * How long, in milliseconds, after the last key press the filter is put in the address.
 */
const FILTER_ADDRESS_DELAY = 300;

/**
 * Shows the table of a page. The developer can sort its rows by a column, filter them by the
 * text they contain and by the values of a column, open a row to see its details, reveal the
 * cells that hold a secret, choose another option in the cells that offer a choice, and click
 * the buttons of the cells that have one.
 */
class ArconiaTablePage extends ArconiaElement {

    static properties = {
        // The API path of the page, where its actions are sent.
        apiPath: { attribute: false },
        columns: { attribute: false },
        // The option lists for the choice cells. Each cell refers to its list by index.
        options: { attribute: false },
        rows: { attribute: false },
        // The index of the column whose values can be used to filter the rows, if any.
        filterColumn: { attribute: false },
        // The index of the column whose text can be copied for the rows shown, if any, and
        // whether it was copied a moment ago.
        copyColumn: { attribute: false },
        copied: { state: true },
        // The text the rows must contain to be shown, and the group they must belong to.
        filter: { state: true },
        group: { state: true },
        // The identifiers of the rows whose details are shown, and the secret cells whose text
        // is shown. The rows themselves are replaced each time the page is loaded again.
        opened: { state: true },
        revealed: { state: true },
    };

    constructor() {
        super();
        this.columns = [];
        this.options = [];
        this.rows = [];
        // The filter is part of the address of the page, so that a filtered table can be linked
        // to, bookmarked and reloaded.
        this.filter = new URLSearchParams(window.location.search).get(FILTER_PARAMETER) ?? '';
        this.group = ANY_GROUP;
        this.opened = new Set();
        this.revealed = new Set();
        // The buttons whose action is running.
        this.acting = new Set();
        this.shownRows = [];
        this.optionItems = [];
        this.columnGrowth = [];
        this.sortable = [];
        this.groupItems = [];
    }

    /**
     * The rows that pass the filters. The text of a secret cell is not searched, so that typing
     * doesn't reveal its content.
     */
    willUpdate(changes) {
        if (changes.has('rows')) {
            // The sort key of each cell: its text, ignoring case. The text of a secret cell is
            // left out, so that the order of the rows doesn't reveal its content.
            for (const row of this.rows) {
                row.sort = row.cells.map((cell) => (kindOf(cell).readable ? sortKey(cell.text) : ''));
            }
        }
        if (changes.has('rows') || changes.has('columns')) {
            // A column with nothing to sort by, such as a column of buttons, is not sortable.
            this.sortable = this.columns.map((column, index) => !this.rows.length || this.rows.some((row) => kindOf(row.cells[index]).readable));
            let position = 0;
            this.columnGrowth = this.columns.map((column, index) => {
                const compact = this.rows.length > 0 && this.rows.some((row) => kindOf(row.cells[index]).compact)
                    && this.rows.every((row) => kindOf(row.cells[index]).compact || isEmpty(row.cells[index]));
                if (compact) {
                    return 0;
                }
                return COLUMN_GROWTH[position++] ?? laterGrowth(this.rows, index);
            });
        }
        if (changes.has('options')) {
            this.optionItems = this.options.map((options) => options.map((option) => ({ label: option, value: option })));
        }
        if (changes.has('rows') || changes.has('columns')) {
            const groups = this.filterColumn == null ? [] : [...new Set(this.rows.map((row) => this.groupOf(row)).filter(Boolean))];
            this.groupItems = groups.length > 1
                ? [{ label: `${this.columns[this.filterColumn]}: any`, value: ANY_GROUP }, ...groups.map((group) => ({ label: group, value: group }))]
                : [];
            // A group that no row has anymore cannot be selected, so the selection is reset.
            if (!this.groupItems.some((item) => item.value === this.group)) {
                this.group = ANY_GROUP;
            }
        }
        if (changes.has('rows') || changes.has('filter') || changes.has('group')) {
            const filter = this.filter.trim().toLowerCase();
            this.shownRows = this.rows.filter((row) => (this.group === ANY_GROUP || this.groupOf(row) === this.group)
                && (!filter || row.cells.some((cell) => kindOf(cell).readable && cell.text.toLowerCase().includes(filter))));
        }
    }

    /**
     * Activating a row opens its details, and activating it again closes them. The table
     * activates a row on a click and on the Space key, but not when the click is on a button
     * in the row or inside the details. The button at the start of the row also opens and
     * closes them, and shows whether they are open.
     */
    toggle(row) {
        if (!hasDetails(row)) {
            return;
        }
        const opened = new Set(this.opened);
        if (!opened.delete(row.id)) {
            opened.add(row.id);
        }
        this.opened = opened;
    }

    /**
     * The Enter key also opens and closes a row, like the Space key. By default the table uses
     * it to move into a cell, and it still does for a row without details, which has nothing
     * to open. A button or a choice in a cell keeps the key for itself.
     */
    toggleOnEnter(event) {
        if (event.key !== 'Enter' || event.composedPath().some((element) => ['vaadin-button', 'vaadin-select', 'a'].includes(element.localName))) {
            return;
        }
        const context = event.currentTarget.getEventContext(event);
        if (context.section === 'body' && context.item && hasDetails(context.item)) {
            event.stopPropagation();
            this.toggle(context.item);
        }
    }

    toggleSecret(key) {
        const revealed = new Set(this.revealed);
        if (!revealed.delete(key)) {
            revealed.add(key);
        }
        this.revealed = revealed;
    }

    /**
     * Runs the action of a choice cell with the option the developer selected. When it fails,
     * the cell goes back to its previous value.
     */
    async choose(select, row, cell) {
        const value = select.value;
        if (value === cell.text) {
            return;
        }
        if (await this.act(row, cell, value)) {
            cell.text = value;
        } else if (select.row === row) {
            // The table reuses the same cells for other rows as the developer scrolls, so the
            // cell may be showing another row by now.
            select.value = cell.text;
        }
    }

    /**
     * Runs the action of a button cell. While the action is running, another click on the
     * button does nothing, so that the action is not sent twice. The button is not disabled in
     * the meantime: it would lose the focus, and a developer using the keyboard would lose
     * their place.
     */
    async press(row, cell) {
        const key = `${row.id}\n${cell.action}`;
        if (this.acting.has(key)) {
            return;
        }
        this.acting.add(key);
        try {
            await this.act(row, cell, '');
        } finally {
            this.acting.delete(key);
        }
    }

    /**
     * Sends the action of a cell for a row, with a value, and returns whether it succeeded. On
     * success, the page is loaded again, because a change to one row can affect other rows. On
     * failure, the developer sees the reason.
     */
    async act(row, cell, value) {
        try {
            await post(`${this.apiPath}/actions/${encodeURIComponent(cell.action)}`, { target: row.id, value });
            this.dispatchEvent(new CustomEvent('arconia-change', { bubbles: true }));
            return true;
        } catch (error) {
            tell(error.message);
            return false;
        }
    }

    /**
     * Copies the text of the copy column of the page, for the rows that are shown, one row per
     * line, as the console does for its lines.
     */
    async copy(rows) {
        const lines = rows.map((row) => row.cells[this.copyColumn]).filter((cell) => cell && kindOf(cell).readable).map((cell) => cell.text);
        await copyText(this, lines.join('\n'));
    }

    render() {
        const rows = this.shownRows;
        return html`
            <div class="toolbar">
                <vaadin-text-field placeholder="Filter" accessible-name="Filter the rows of the table" clear-button-visible
                        .value=${this.filter} @value-changed=${(event) => this.setFilter(event.detail.value)}>
                    <vaadin-icon slot="prefix" src=${iconPath('search')}></vaadin-icon>
                </vaadin-text-field>
                ${this.groupItems.length ? html`
                    <vaadin-select accessible-name=${this.columns[this.filterColumn]} .value=${this.group}
                            .items=${this.groupItems}
                            @value-changed=${(event) => { this.group = event.detail.value; }}>
                    </vaadin-select>
                ` : nothing}
                <span class="count">${rows.length === this.rows.length ? counted(rows.length, 'row') : `${rows.length} of ${counted(this.rows.length, 'row')}`}</span>
                ${this.copyColumn != null && navigator.clipboard ? html`
                    <vaadin-button theme="tertiary small" ?disabled=${!rows.length} @click=${() => this.copy(rows)}>
                        <vaadin-icon slot="prefix" src=${iconPath(this.copied ? 'check' : 'copy')}></vaadin-icon>
                        ${this.copied ? 'Copied' : 'Copy'}
                    </vaadin-button>
                ` : nothing}
            </div>
            <vaadin-grid .items=${rows} item-id-path="id" .detailsOpenedItems=${rows.filter((row) => this.opened.has(row.id))}
                    @cell-activate=${(event) => this.toggle(event.detail.model.item)}
                    @keydown=${{ handleEvent: (event) => this.toggleOnEnter(event), capture: true }}
                    ${gridRowDetailsRenderer((row) => this.renderDetails(row), [])}>
                <span slot="empty-state">${this.rows.length ? 'No rows match the filter.' : 'Nothing to show here yet.'}</span>
                <vaadin-grid-column width="2.75rem" flex-grow="0" frozen
                        ${columnHeaderRenderer(() => html`<span class="visually-hidden">Details</span>`, [])}
                        ${columnBodyRenderer((row) => this.renderToggle(row), [this.opened])}></vaadin-grid-column>
                ${this.columns.map((column, index) => (this.sortable[index] ? html`
                    <vaadin-grid-sort-column header=${column} path="sort.${index}" resizable flex-grow=${this.columnGrowth[index]}
                            ?auto-width=${this.columnGrowth[index] === 0}
                            ${columnBodyRenderer((row) => this.renderCell(row, index), [this.revealed])}></vaadin-grid-sort-column>
                ` : html`
                    <vaadin-grid-column header=${column} resizable flex-grow=${this.columnGrowth[index]}
                            ?auto-width=${this.columnGrowth[index] === 0}
                            ${columnBodyRenderer((row) => this.renderCell(row, index), [this.revealed])}></vaadin-grid-column>
                `))}
            </vaadin-grid>
        `;
    }

    /**
     * The value of a row in the filter column of the page.
     */
    groupOf(row) {
        const cell = row.cells[this.filterColumn];
        return cell && kindOf(cell).readable ? cell.text : undefined;
    }

    disconnectedCallback() {
        clearTimeout(this.filterTimer);
        super.disconnectedCallback();
    }

    /**
     * Filters the rows by a text, which also replaces the filter in the address of the page.
     * The rows are filtered at once. The address is replaced once the developer stops typing,
     * because browsers limit how often a page can change its address, and only if the table
     * is still shown by then.
     */
    setFilter(filter) {
        if (filter === this.filter) {
            return;
        }
        this.filter = filter;
        clearTimeout(this.filterTimer);
        this.filterTimer = setTimeout(() => {
            const url = new URL(window.location.href);
            if (filter) {
                url.searchParams.set(FILTER_PARAMETER, filter);
            } else {
                url.searchParams.delete(FILTER_PARAMETER);
            }
            window.history.replaceState(window.history.state, '', url);
        }, FILTER_ADDRESS_DELAY);
    }

    renderToggle(row) {
        if (!hasDetails(row)) {
            return nothing;
        }
        const opened = this.opened.has(row.id);
        return html`
            <vaadin-button class="toggle" theme="tertiary icon" aria-label="Details" aria-expanded=${opened ? 'true' : 'false'}
                    title=${opened ? 'Hide the details' : 'Show the details'} @click=${() => this.toggle(row)}>
                <vaadin-icon src=${iconPath(opened ? 'chevron-down' : 'chevron-right')}></vaadin-icon>
            </vaadin-button>
        `;
    }

    renderCell(row, index) {
        const cell = row.cells[index];
        return cell ? kindOf(cell).render(this, row, cell, index) : nothing;
    }

    /**
     * The content shown below a row when it is opened, as decided by the server: the
     * description of the row, a sentence or two without a label, then the text of the cells that
     * is too long for the table and the details of the row, each with its label.
     */
    renderDetails(row) {
        return html`
            <div class="details">
                ${row.description ? html`<p class="description">${row.description}</p>` : nothing}
                ${row.details ? html`<arconia-info-list .items=${row.details}></arconia-info-list>` : nothing}
            </div>
        `;
    }

}

/**
 * The share of a column after the first two: one unit for each run of characters in its
 * typical text, within bounds. A cell whose text is not readable counts as a short one.
 */
function laterGrowth(rows, index) {
    const lengths = rows.map((row) => {
        const cell = row.cells[index];
        return cell ? (kindOf(cell).readable ? cell.text.length : 8) : 0;
    }).sort((first, second) => first - second);
    const usual = lengths.length ? lengths[Math.min(lengths.length - 1, Math.floor(lengths.length * USUAL_SHARE))] : 0;
    return Math.max(1, Math.min(Math.round(usual / LATER_COLUMN_TEXT), LATER_COLUMN_GROWTH));
}

/**
 * The sort key of a text: the text itself, ignoring case, or its numeric value when it is a
 * whole number, so that 10 comes after 9.
 */
function sortKey(text) {
    return /^\d+$/.test(text) ? text.padStart(12, '0') : text.toLowerCase();
}

/**
 * Whether a cell is empty, in which case it doesn't widen its column.
 */
function isEmpty(cell) {
    return cell?.type === 'text' && !cell.text;
}

/**
 * Everything the table needs to know about each kind of cell, in one place:
 * - whether its text is readable by everyone, and can therefore be searched and sorted;
 * - whether a column of such cells only takes the space it needs;
 * - how it is rendered, given the page, the row, the cell and the index of its column.
 * A kind added on the server is added here, and nowhere else in this file.
 */
const CELLS = new Map([
    ['text', {
        readable: true,
        render(page, row, cell, index) {
            if (index === 0) {
                // The first column holds the subject of the row and is always shown in full. A
                // long name wraps to the next line, preferably at the end of one of its words.
                // Code is shown exactly as written, without extra break opportunities.
                if (cell.code) {
                    return html`<span class="name code">${cell.text}</span>`;
                }
                return html`<span class="name">${breakable(cell.text)}</span>`;
            }
            return html`<span class=${cell.code ? 'code' : nothing} title=${cell.text}>${cell.text}</span>`;
        },
    }],
    ['choice', {
        readable: true,
        render(page, row, cell, index) {
            return html`
                <vaadin-select class="choice" accessible-name="${page.columns[index]} of ${row.cells[0]?.text ?? row.id}"
                        .row=${row} .items=${page.optionItems[cell.options] ?? []} .value=${live(cell.text)}
                        @change=${(event) => page.choose(event.currentTarget, row, cell)}>
                </vaadin-select>
            `;
        },
    }],
    ['status', {
        readable: true,
        compact: true,
        render(page, row, cell) {
            return statusBadge({ text: cell.text, level: cell.level });
        },
    }],
    ['badge', {
        readable: true,
        compact: true,
        render(page, row, cell) {
            // The emphasis of a badge is set by the server, in shades of the accent color.
            return html`<vaadin-badge class=${cell.emphasis ? nothing : 'aura-accent-neutral'} data-emphasis=${cell.emphasis ?? nothing}>${cell.text}</vaadin-badge>`;
        },
    }],
    ['link', {
        readable: true,
        render(page, row, cell) {
            // A link leaves the Dev UI, so it opens in a new tab. A click on it doesn't open
            // the row.
            return html`
                <a class="link" href=${cell.url} target="_blank" rel="noopener noreferrer" title=${cell.text}
                        aria-label="${cell.text} (opens in a new tab)" @click=${(event) => event.stopPropagation()}>${cell.text}</a>
            `;
        },
    }],
    ['button', {
        compact: true,
        render(page, row, cell) {
            return html`
                <vaadin-button class="action" theme="tertiary" aria-label="${cell.text} ${row.cells[0]?.text ?? row.id}"
                        @click=${() => page.press(row, cell)}>${cell.text}</vaadin-button>
            `;
        },
    }],
    ['secret', {
        render(page, row, cell, index) {
            const key = `${row.id}\n${index}`;
            const revealed = page.revealed.has(key);
            return html`
                <span class="secret">
                    ${revealed ? html`<span>${cell.text}</span>` : html`<span aria-hidden="true">••••••••</span><span class="visually-hidden">Hidden value</span>`}
                    <vaadin-button theme="tertiary icon" aria-label=${revealed ? 'Hide the value' : 'Show the value'}
                            title=${revealed ? 'Hide the value' : 'Show the value'} @click=${() => page.toggleSecret(key)}>
                        <vaadin-icon src=${iconPath(revealed ? 'eye-off' : 'eye')}></vaadin-icon>
                    </vaadin-button>
                </span>
            `;
        },
    }],
]);

/**
 * The entry for the kind of a cell. A kind this page doesn't know yet is treated as a
 * secret, so that it is never shown by mistake.
 */
function kindOf(cell) {
    return CELLS.get(cell?.type) ?? CELLS.get('secret');
}

/**
 * Whether a row has details to show when it is opened.
 */
function hasDetails(row) {
    return !!(row?.details || row?.description);
}

customElements.define('arconia-table-page', ArconiaTablePage);
