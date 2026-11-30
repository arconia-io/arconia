import { html, nothing } from 'lit';
import { ArconiaElement } from './arconia-element.js';
import '@vaadin/badge';
import '@vaadin/button';
import '@vaadin/card';
import '@vaadin/dialog';
import '@vaadin/icon';
import { post } from './api.js';
import { tell } from './notice.js';
import { iconPath, logPath, moduleActionApiPath, modulePagePath } from './paths.js';
import './arconia-info-list.js';
import './arconia-log-view.js';
import './arconia-message.js';
import { statusBadge } from './status.js';
import { aboutLinks, versionsButton } from './versions.js';

/**
 * Shows the cards of a page, or the cards of the modules. A module card has everything a
 * regular card has, plus the links to its pages, the buttons for its actions, and, behind a
 * button in its footer, the versions of its libraries.
 * <p>
 * Everything a card can open is shown as one list of rows, whatever it opens: a page of a
 * module, a link to a page outside the Dev UI, or a log in a dialog. A row starts with an
 * icon for what it opens and ends with an icon for how it opens: in the Dev UI, in a new tab,
 * or over the page. Buttons are reserved for things that change something.
 */
class ArconiaCardsPage extends ArconiaElement {

    static properties = {
        // The API path of the page the cards belong to, used for their logs.
        apiPath: { attribute: false },
        cards: { attribute: false },
        // The actions that are running, which cannot be started again until they finish.
        acting: { state: true },
        // The log shown in the dialog, if any: its card and the label of its item.
        log: { state: true },
        // The action waiting for confirmation, if any: its card and its item.
        confirming: { state: true },
    };

    constructor() {
        super();
        this.acting = new Set();
    }

    /**
     * Runs an action of a module. On success, the developer sees the message of the action, if
     * it has one, and the cards are loaded again to show the effect. On failure, the developer
     * sees the reason.
     */
    async act(card, item) {
        const key = `${card.id}\n${item.action}`;
        this.acting = new Set(this.acting).add(key);
        try {
            await post(moduleActionApiPath(card.id, item.action));
            if (item.message) {
                tell(item.message);
            }
            this.dispatchEvent(new CustomEvent('arconia-change', { bubbles: true }));
        } catch (error) {
            tell(error.message);
        } finally {
            const acting = new Set(this.acting);
            acting.delete(key);
            this.acting = acting;
        }
    }

    render() {
        if (!this.cards?.length) {
            return html`<arconia-message text="Nothing to show here yet."></arconia-message>`;
        }
        return html`
            ${this.cards.map((card) => this.renderCard(card))}
            ${this.renderLogDialog()}
            ${this.renderConfirmation()}
        `;
    }

    /**
     * An action that cannot be undone takes two steps: the developer first reads what it does,
     * and it runs once they confirm. The dialog uses the title set by the action, or else the
     * name of the action and of its subject. The confirm button repeats the name of the action,
     * in the color for irreversible actions. Closing the dialog any other way cancels.
     */
    renderConfirmation() {
        const confirming = this.confirming;
        const close = () => { this.confirming = undefined; };
        const agree = () => {
            close();
            // Not awaited: the dialog closes right away, and the action reports its own failure.
            void this.act(confirming.card, confirming.item);
        };
        return html`
            <vaadin-dialog class="arconia-confirmation" header-title=${confirming ? (confirming.item.confirmationTitle ?? `${confirming.item.label}: ${confirming.card.title}`) : ''}
                    .opened=${!!confirming} width="min(28rem, 90vw)"
                    @opened-changed=${(event) => { if (!event.detail.value) close(); }}>
                ${confirming ? html`
                    <p>${confirming.item.confirmation}</p>
                    <vaadin-button slot="footer" theme="tertiary" @click=${close}>Cancel</vaadin-button>
                    <vaadin-button slot="footer" theme="primary error" @click=${agree}>${confirming.item.label}</vaadin-button>
                ` : nothing}
            </vaadin-dialog>
        `;
    }

    /**
     * The log is followed while the dialog is open, and stops when it is closed. The log of a
     * card comes from something other than the application, such as a container. So local
     * addresses in it are not turned into links: they don't point to what they appear to.
     */
    renderLogDialog() {
        const close = () => { this.log = undefined; };
        return html`
            <vaadin-dialog header-title=${this.log ? `${this.log.card.title}: ${this.log.item}` : ''}
                    .opened=${!!this.log} resizable draggable
                    width="min(72rem, 90vw)" height="75vh"
                    @opened-changed=${(event) => { if (!event.detail.value) close(); }}>
                <vaadin-button slot="header-content" theme="tertiary icon" aria-label="Close" @click=${close}>
                    <vaadin-icon src=${iconPath('x')}></vaadin-icon>
                </vaadin-button>
                ${this.log ? html`
                    <arconia-log-view remote-links-only url=${logPath(this.apiPath, this.log.card.id, this.log.item)}></arconia-log-view>
                ` : nothing}
            </vaadin-dialog>
        `;
    }

    /**
     * The header of a card has its icon, its title, its tags and its status. Its description
     * follows, as wide as the card, then its information, the list of things it can open (its
     * pages first, then its links and its logs in the order of its items), and its actions.
     * The footer of the card, below a line, is the same on every card: the links to read more
     * about it at the start, as icons, and at the end the button that shows the versions of its
     * libraries. A card whose content could not be loaded shows the reason instead.
     */
    renderCard(card) {
        const items = card.items ?? [];
        const information = items.filter((item) => item.type === 'info' || item.type === 'mapping');
        const openable = items.filter((item) => item.type === 'link' || item.type === 'log');
        const actions = items.filter((item) => item.type === 'action');
        const pages = card.pages ?? [];
        const libraries = card.libraries ?? [];
        return html`
            <vaadin-card card-title=${card.title}>
                ${card.icon ? html`<vaadin-icon slot="header-prefix" src=${iconPath(card.icon)} aria-hidden="true"></vaadin-icon>` : nothing}
                ${card.tags?.length || card.status ? html`
                    <span slot="header-suffix" class="badges">
                        ${(card.tags ?? []).map((tag) => this.renderTag(tag))}
                        ${card.status ? statusBadge(card.status) : nothing}
                    </span>
                ` : nothing}
                ${card.description ? html`<p class="description">${card.description}</p>` : nothing}
                ${card.error ? html`<p class="error" role="alert">${card.error}</p>` : nothing}
                ${information.length ? html`<arconia-info-list .items=${information}></arconia-info-list>` : nothing}
                ${pages.length || openable.length ? html`
                    <ul class="open" aria-label="Pages and links of ${card.title}">
                        ${pages.map((page) => this.renderPage(card, page))}
                        ${openable.map((item) => (item.type === 'link' ? this.renderLink(item) : this.renderLog(card, item)))}
                    </ul>
                ` : nothing}
                ${actions.length ? html`<div class="actions">${actions.map((item) => this.renderAction(card, item))}</div>` : nothing}
                ${card.documentation || card.propertiesPrefix || libraries.length ? html`
                    <div class="footer">
                        ${aboutLinks(card)}
                        ${libraries.length ? versionsButton(card, 'top-end') : nothing}
                    </div>
                ` : nothing}
            </vaadin-card>
        `;
    }

    /**
     * A tag of a card, shown before its status at the end of its header. The header has room
     * for one element there, which holds all the tags. A tag is a subtle badge: it shows what
     * makes the card different, not whether something is wrong. Its meaning is shown when the
     * developer points at it, and is available to assistive technologies.
     */
    renderTag(tag) {
        return html`
            <vaadin-badge class="tag aura-accent-neutral" title=${tag.description ?? nothing}>
                ${tag.text}${tag.description ? html`<span class="visually-hidden">: ${tag.description}</span>` : nothing}
            </vaadin-badge>
        `;
    }

    renderLink(item) {
        return html`
            <li>
                <a href=${item.url} target="_blank" rel="noopener noreferrer">
                    <vaadin-icon src=${iconPath(item.icon ?? 'globe')} aria-hidden="true"></vaadin-icon>
                    <span class="title">${item.label}</span>
                    <span class="visually-hidden">(opens in a new tab)</span>
                    <vaadin-icon class="how" src=${iconPath('external-link')} aria-hidden="true"></vaadin-icon>
                </a>
            </li>
        `;
    }

    /**
     * The link to a page of a module, with the count provided by the module, such as how many
     * rows its table has.
     */
    renderPage(card, page) {
        return html`
            <li>
                <a href=${modulePagePath(card.id, page.id)}>
                    <vaadin-icon src=${iconPath(page.icon)} aria-hidden="true"></vaadin-icon>
                    <span class="title">${page.title}</span>
                    ${page.count != null ? html`<vaadin-badge class="aura-accent-neutral">${page.count}</vaadin-badge>` : nothing}
                    <vaadin-icon class="how" src=${iconPath('chevron-right')} aria-hidden="true"></vaadin-icon>
                </a>
            </li>
        `;
    }

    /**
     * An action that requires confirmation cannot be undone. Its button uses the color for
     * irreversible actions, so that it stands out from the others before it is clicked.
     */
    renderAction(card, item) {
        return html`
            <vaadin-button ?disabled=${this.acting.has(`${card.id}\n${item.action}`)} aria-haspopup=${item.confirmation ? 'dialog' : nothing}
                    theme=${item.confirmation ? 'error' : nothing}
                    @click=${() => (item.confirmation ? this.confirming = { card, item } : this.act(card, item))}>
                ${item.icon ? html`<vaadin-icon slot="prefix" src=${iconPath(item.icon)}></vaadin-icon>` : nothing}
                ${item.label}
            </vaadin-button>
        `;
    }

    /**
     * A log opens in a dialog of this page, so its row is a button and not a link.
     */
    renderLog(card, item) {
        return html`
            <li>
                <button type="button" aria-haspopup="dialog" @click=${() => { this.log = { card, item: item.label }; }}>
                    <vaadin-icon src=${iconPath('scroll-text')} aria-hidden="true"></vaadin-icon>
                    <span class="title">${item.label}</span>
                    <vaadin-icon class="how" src=${iconPath('maximize-2')} aria-hidden="true"></vaadin-icon>
                </button>
            </li>
        `;
    }

}

customElements.define('arconia-cards-page', ArconiaCardsPage);
