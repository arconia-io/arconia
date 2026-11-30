import { html, nothing } from 'lit';
import { ArconiaElement } from './arconia-element.js';
import { getJson, RETRY_DELAY } from './api.js';
import '@vaadin/icon';
import { iconPath, modulePagePath, pageApiPath, pagePath } from './paths.js';
import './arconia-cards-page.js';
import './arconia-message.js';
import './arconia-overview-page.js';
import './arconia-table-page.js';
import { aboutLinks, versionsButton } from './versions.js';

/**
 * The title set by the server for the Dev UI, which contains the name of the application.
 */
const BASE_TITLE = document.title;

/**
 * Shows one page of the Dev UI and loads its content from the API. It is either a page of
 * the navigation, or a page of a module, which comes with its module and the other pages of
 * that module.
 */
class ArconiaPage extends ArconiaElement {

    static properties = {
        // The identifier of the page, from its address, and the identifier of its module, if
        // any.
        pageId: { attribute: false },
        moduleId: { attribute: false },
        page: { state: true },
        // The module the page belongs to, if any, as the server describes it.
        module: { state: true },
        failure: { state: true },
        // Whether the application has no page with the identifier from the address.
        notFound: { state: true },
        // Whether the page could not be loaded because the application cannot be reached.
        waiting: { state: true },
    };

    willUpdate(changes) {
        if (changes.has('pageId') || changes.has('moduleId')) {
            void this.load(this.pageId);
        }
        if (changes.has('page')) {
            // The browser tab shows the title of the current page, so that several tabs of the
            // Dev UI, and the history entries, are easy to distinguish.
            const titles = [this.page?.title, this.page && this.module?.title, BASE_TITLE];
            document.title = titles.filter(Boolean).join(' · ');
        }
    }

    disconnectedCallback() {
        clearTimeout(this.retry);
        // The page that replaces it, such as the page for an unknown address, may have no
        // title of its own.
        document.title = BASE_TITLE;
        super.disconnectedCallback();
    }

    /**
     * Loads the content of a page, which is a snapshot of the application at the time it was
     * loaded. Reloading the page in the browser loads it again at any time. When the page is
     * already shown, its content can stay on screen until the new content has arrived, so that
     * it doesn't flicker.
     */
    async load(id, { keepContent = false } = {}) {
        clearTimeout(this.retry);
        // Only the response to the latest request counts, whatever order the responses arrive in.
        const request = this.request = (this.request ?? 0) + 1;
        if (!keepContent) {
            this.page = undefined;
            this.failure = undefined;
            this.notFound = false;
            this.waiting = false;
        }
        try {
            const answer = await getJson(pageApiPath(id, this.moduleId));
            // A page that is no longer shown has nothing to show its content in.
            if (this.isConnected && request === this.request) {
                this.module = this.moduleId ? answer.module : undefined;
                this.page = this.moduleId ? answer.page : answer;
                this.failure = undefined;
                this.notFound = false;
                this.waiting = false;
            }
        } catch (error) {
            // A page that is no longer shown has nothing to report and nothing to wait for.
            if (this.isConnected && request === this.request) {
                this.failure = error.message;
                this.notFound = error.status === 404;
                this.waiting = !!error.unreachable;
                if (error.unreachable) {
                    // The application is most likely being restarted and will be back soon.
                    this.retry = setTimeout(() => this.load(id, { keepContent: true }), RETRY_DELAY);
                }
            }
        }
    }

    render() {
        if (this.waiting) {
            return html`<arconia-message waiting></arconia-message>`;
        }
        if (this.notFound) {
            return html`<arconia-message not-found></arconia-message>`;
        }
        if (this.failure) {
            return html`<arconia-message error heading="This page couldn't load" text=${this.failure}></arconia-message>`;
        }
        if (!this.page) {
            return html`<arconia-message plain text="Loading..."></arconia-message>`;
        }
        return html`
            ${this.module ? this.renderModule(this.module, this.page) : this.renderTitle(this.page)}
            ${this.renderContent(this.page)}
        `;
    }

    /**
     * The title of a page. The overview starts with a summary that names the application, so
     * its title would only repeat the navigation: it is kept for assistive technologies.
     */
    renderTitle(page) {
        return html`<h1 class=${page.type === 'overview' ? 'visually-hidden' : nothing}>${page.title}</h1>`;
    }

    /**
     * The header of a module page: the link back to the modules, the module, and at the end the
     * same things as in the footer of its card, in the same order: the links to read more about
     * it and the button for the versions of its libraries. Then its pages, as tabs to switch
     * between them. The pages are links, because each has its own address.
     */
    renderModule(module, page) {
        return html`
            <a class="back" href=${pagePath('modules')}>
                <vaadin-icon src=${iconPath('arrow-left')} aria-hidden="true"></vaadin-icon>
                Modules
            </a>
            <header class="module">
                <vaadin-icon src=${iconPath(module.icon)} aria-hidden="true"></vaadin-icon>
                <h1>${module.title}</h1>
                ${aboutLinks(module)}
                ${module.libraries?.length ? versionsButton(module, 'bottom-end') : nothing}
            </header>
            <nav class="tabs" aria-label="Pages of ${module.title}">
                ${module.pages.map((modulePage) => html`
                    <a href=${modulePagePath(module.id, modulePage.id)} aria-current=${modulePage.id === page.id ? 'page' : nothing}>
                        <vaadin-icon src=${iconPath(modulePage.icon)} aria-hidden="true"></vaadin-icon>
                        ${modulePage.title}
                    </a>
                `)}
            </nav>
        `;
    }

    /**
     * A page that changed something in the application is loaded again, to show the current
     * state of the application.
     */
    renderContent(page) {
        const reload = () => this.load(this.pageId, { keepContent: true });
        switch (page.type) {
            case 'overview':
                return html`<arconia-overview-page .page=${page}></arconia-overview-page>`;
            case 'modules':
                return html`<arconia-cards-page class="modules" .cards=${page.modules} @arconia-change=${reload}></arconia-cards-page>`;
            case 'table':
                return html`<arconia-table-page .apiPath=${pageApiPath(page.id, this.moduleId)} .columns=${page.table.columns}
                        .filterColumn=${page.table.filterColumn} .copyColumn=${page.table.copyColumn} .options=${page.table.options ?? []} .rows=${page.table.rows}
                        @arconia-change=${reload}></arconia-table-page>`;
            case 'cards':
                return html`<arconia-cards-page .apiPath=${pageApiPath(page.id, this.moduleId)} class=${page.cardWidth ?? nothing}
                        .cards=${page.cards}></arconia-cards-page>`;
            default:
                return html`<arconia-message text="This version of the Dev UI cannot show this kind of page."></arconia-message>`;
        }
    }

}

customElements.define('arconia-page', ArconiaPage);
