import { html, nothing } from 'lit';
import '@vaadin/button';
import '@vaadin/icon';
import '@vaadin/text-field';
import { ArconiaElement } from './arconia-element.js';
import { copyText } from './clipboard.js';
import { counted } from './counted.js';
import { UNREACHABLE } from './api.js';
import { iconPath } from './paths.js';

/**
 * The number of lines kept on screen. Older lines are dropped as new ones arrive.
 */
const MAX_LINES = 5000;

/**
 * Shows the lines of a log as they arrive. A toolbar lets the developer filter the lines by
 * text, copy the lines shown, clear the lines received so far and jump back to the latest
 * line. The lines themselves are below it, in an area that scrolls on its own.
 * <p>
 * Given the address of a log in the API of the Dev UI, the element follows it for as long as
 * it is on the page. Otherwise the code that uses the element adds the lines to it, and can
 * set how a line is rendered, which text it is searched by, and what else decides whether it
 * is shown.
 */
class ArconiaLogView extends ArconiaElement {

    static properties = {
        // The address of a log of plain lines to follow, if any.
        url: { type: String },
        // Whether local addresses in the lines are left as plain text, for a log that was not
        // written on this machine, such as the log of a container.
        remoteLinksOnly: { type: Boolean, attribute: 'remote-links-only' },
        // A status message about the log, for example that it has ended.
        status: { type: String },
        // Extra content for the toolbar: "leading" goes before the filter, and "trailing" goes
        // just before the buttons at the end.
        leading: { attribute: false },
        trailing: { attribute: false },
        // The text the lines must contain to be shown.
        filter: { state: true },
        // Whether the end of the log, where new lines appear, is in view.
        atEnd: { state: true },
        // How many lines are kept, and how many of them are shown.
        total: { state: true },
        shown: { state: true },
        // Whether the lines have just been copied, which the button shows for a moment.
        copied: { state: true },
    };

    constructor() {
        super();
        this.filter = '';
        this.atEnd = true;
        this.total = 0;
        this.shown = 0;
        // The lines received since the last time the screen was updated. A log can produce
        // many lines at once, so they are added to the screen together, once per frame.
        this.pending = [];
        // How a line is rendered, which text it is searched by and copied as, and what else
        // decides whether it is shown. By default a line is a plain text.
        this.lineElement = (line) => linked(Object.assign(document.createElement('div'), { className: 'line', textContent: line }),
            this.remoteLinksOnly ? isRemote : undefined);
        this.lineText = (line) => line;
        this.lineCopy = (line) => line;
        this.accepts = () => true;
    }

    updated(changes) {
        if (changes.has('url') && this.url) {
            this.follow();
        }
    }

    disconnectedCallback() {
        this.events?.close();
        this.unmark();
        cancelAnimationFrame(this.frame);
        this.frame = undefined;
        clearTimeout(this.copiedTimer);
        super.disconnectedCallback();
    }

    follow() {
        this.events?.close();
        this.clear();
        this.status = undefined;
        this.events = new EventSource(this.url);
        this.events.onmessage = (event) => this.append(event.data);
        this.events.addEventListener('end', () => this.stop('The log has ended.'));
        this.events.addEventListener('failure', (event) => this.stop(`Can't follow this log: ${event.data}`));
        // Otherwise the browser would reconnect on its own and the log would start over.
        this.events.onerror = () => this.stop(UNREACHABLE);
    }

    stop(status) {
        this.events.close();
        this.status = status;
    }

    get output() {
        return this.querySelector('.lines');
    }

    /**
     * Adds a line to the log.
     */
    append(line) {
        this.pending.push(line);
        // A background tab is not rendered, so its lines wait. Only the most recent ones
        // would be shown anyway.
        if (this.pending.length > 2 * MAX_LINES) {
            this.pending = this.pending.slice(-MAX_LINES);
        }
        this.frame ??= requestAnimationFrame(() => {
            this.frame = undefined;
            this.show(this.pending);
            this.pending = [];
        });
    }

    /**
     * Shows lines, drops the oldest ones beyond the limit, and keeps the end of the log in
     * view unless the developer scrolled up. Each line is an element that keeps a reference to
     * its line, and is hidden when it doesn't pass the filters.
     */
    show(lines) {
        const output = this.output;
        const atEnd = this.isAtEnd();
        const elements = lines.map((line) => {
            const element = this.lineElement(line);
            element.line = line;
            element.hidden = !this.matches(line);
            return element;
        });
        output.append(...elements);
        this.mark(elements);
        while (output.childElementCount > MAX_LINES) {
            const oldest = output.firstElementChild;
            this.unmark([oldest]);
            oldest.remove();
        }
        this.count();
        if (atEnd) {
            this.jumpToEnd();
        }
    }

    matches(line) {
        const filter = this.filter.trim().toLowerCase();
        return this.accepts(line) && (!filter || this.lineText(line).toLowerCase().includes(filter));
    }

    /**
     * Applies the filters again to the lines on screen, after one of them has changed.
     */
    refilter() {
        for (const element of this.output.children) {
            element.hidden = !this.matches(element.line);
        }
        this.unmark();
        this.mark(this.output.children);
        this.count();
        this.jumpToEnd();
    }

    /**
     * Highlights the filter text in the lines that are shown, so that it is easy to spot in a
     * long line. The browser paints the highlights over the text without changing it. A line
     * can match on text that is not on screen, such as the full name of its logger, and then
     * has no highlight.
     */
    mark(elements) {
        const filter = this.filter.trim().toLowerCase();
        if (!filter || !matchHighlight) {
            return;
        }
        for (const element of elements) {
            if (element.hidden) {
                continue;
            }
            const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
            for (let text = texts.nextNode(); text; text = texts.nextNode()) {
                const content = text.data.toLowerCase();
                for (let at = content.indexOf(filter); at >= 0; at = content.indexOf(filter, at + filter.length)) {
                    const range = new Range();
                    range.setStart(text, at);
                    range.setEnd(text, at + filter.length);
                    (element.marks ??= []).push(range);
                    matchHighlight.add(range);
                }
            }
        }
    }

    /**
     * Removes the highlights of the given lines, or of every line on screen. Each line keeps
     * its own highlights, so they are released when the line leaves the screen.
     */
    unmark(elements = this.output?.children ?? []) {
        for (const element of elements) {
            element.marks?.forEach((range) => matchHighlight.delete(range));
            element.marks = undefined;
        }
    }

    count() {
        this.total = this.output.childElementCount;
        this.shown = this.output.querySelectorAll(':scope > :not([hidden])').length;
    }

    isAtEnd() {
        const output = this.output;
        return output.scrollHeight - output.scrollTop - output.clientHeight < 40;
    }

    jumpToEnd() {
        this.output.scrollTop = this.output.scrollHeight;
        this.atEnd = true;
    }

    /**
     * Copies the lines that are shown, which are the ones that pass the filters, as plain text.
     */
    async copy() {
        const lines = [...this.output.children].filter((element) => !element.hidden).map((element) => this.lineCopy(element.line));
        await copyText(this, lines.join('\n'));
    }

    /**
     * Removes the lines received so far from the screen. The log itself is not affected, and
     * the lines that follow are shown as they arrive.
     */
    clear() {
        this.pending = [];
        this.unmark();
        this.output?.replaceChildren();
        this.total = 0;
        this.shown = 0;
        this.atEnd = true;
    }

    render() {
        const count = this.shown === this.total ? counted(this.total, 'line') : `${this.shown} of ${counted(this.total, 'line')}`;
        return html`
            <div class="toolbar">
                ${this.leading ?? nothing}
                <vaadin-text-field theme="small" placeholder="Filter" accessible-name="Filter the lines of the log" clear-button-visible
                        .value=${this.filter} @value-changed=${(event) => { this.filter = event.detail.value; this.refilter(); }}>
                    <vaadin-icon slot="prefix" src=${iconPath('search')}></vaadin-icon>
                </vaadin-text-field>
                <span class="count">${count}${this.status ? '. ' : nothing}<span role="status">${this.status ?? nothing}</span></span>
                ${this.atEnd ? nothing : html`
                    <vaadin-button theme="tertiary small" @click=${() => this.jumpToEnd()}>
                        <vaadin-icon slot="prefix" src=${iconPath('arrow-down-to-line')}></vaadin-icon>
                        Jump to latest
                    </vaadin-button>
                `}
                ${this.trailing ?? nothing}
                ${navigator.clipboard ? html`
                    <vaadin-button theme="tertiary small" ?disabled=${!this.shown} @click=${() => this.copy()}>
                        <vaadin-icon slot="prefix" src=${iconPath(this.copied ? 'check' : 'copy')}></vaadin-icon>
                        ${this.copied ? 'Copied' : 'Copy'}
                    </vaadin-button>
                ` : nothing}
                <vaadin-button theme="tertiary small" ?disabled=${!this.total} @click=${() => this.clear()}>
                    <vaadin-icon slot="prefix" src=${iconPath('eraser')}></vaadin-icon>
                    Clear
                </vaadin-button>
            </div>
            <div class="lines" ?data-empty=${!this.shown} tabindex="0" role="log" aria-live="off" aria-label="Log" @scroll=${() => { this.atEnd = this.isAtEnd(); }}></div>
        `;
    }

}

/**
 * The highlights of the filter text in the lines of every log on the page. The stylesheet
 * sets their color. A browser without support for them shows the lines without highlights.
 */
const matchHighlight = globalThis.Highlight && CSS.highlights ? new Highlight() : undefined;
if (matchHighlight) {
    CSS.highlights.set('arconia-log-match', matchHighlight);
}

/**
 * A web address in a text, up to the first space or quote. Punctuation that ends a sentence
 * or closes a bracket right after it is not part of the address.
 */
const WEB_ADDRESS = /https?:\/\/[^\s<>"'`]+/g;

const TRAILING_PUNCTUATION = '.,;:!?)]}';

/**
 * A web address without the punctuation that ends a sentence or closes a bracket right after
 * it. The characters are dropped one by one from the end, so the time this takes is bounded
 * by the length of the address, whatever it contains.
 */
function withoutTrailingPunctuation(address) {
    let end = address.length;
    while (end > 0 && TRAILING_PUNCTUATION.includes(address[end - 1])) {
        end--;
    }
    return address.substring(0, end);
}

/**
 * Whether a web address points to another machine. In a log written somewhere else, such as
 * in a container, "localhost" means that container, and its ports are not the ports of this
 * machine. A link to such an address would lead nowhere, or to something else.
 */
function isRemote(address) {
    let host;
    try {
        host = new URL(address).hostname;
    } catch {
        return false;
    }
    return !(host === 'localhost' || host.endsWith('.localhost') || host === '0.0.0.0' || host === '[::1]' || host === '[::]'
        || host.startsWith('127.'));
}

/**
 * Turns the web addresses in the text of an element into links that open in a new tab. The
 * rest of the text is left unchanged, and so are the addresses rejected by the caller, when
 * the caller passes a function to accept them.
 */
export function linked(element, accepts = () => true) {
    const text = element.textContent;
    const parts = [];
    let end = 0;
    for (const match of text.matchAll(WEB_ADDRESS)) {
        const address = withoutTrailingPunctuation(match[0]);
        if (!accepts(address)) {
            continue;
        }
        const link = document.createElement('a');
        link.href = address;
        link.textContent = address;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        parts.push(text.substring(end, match.index), link);
        end = match.index + address.length;
    }
    if (parts.length) {
        element.replaceChildren(...parts, text.substring(end));
    }
    return element;
}

customElements.define('arconia-log-view', ArconiaLogView);
