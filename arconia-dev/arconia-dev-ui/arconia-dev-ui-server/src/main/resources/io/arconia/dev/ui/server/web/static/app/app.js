import { html, nothing } from 'lit';
import { keyed } from 'lit/directives/keyed.js';
import { ArconiaElement } from './arconia-element.js';
import '@vaadin/app-layout';
import '@vaadin/app-layout/vaadin-drawer-toggle.js';
import '@vaadin/badge';
import '@vaadin/button';
import '@vaadin/icon';
import '@vaadin/popover';
import '@vaadin/side-nav';
import '@vaadin/side-nav/vaadin-side-nav-item.js';
import { getJson, post, RETRY_DELAY } from './api.js';
import { colorScheme, nextColorScheme } from './color-scheme.js';
import { tell } from './notice.js';
import { applicationLogs, applicationName, applicationRestart, applicationVersion, arconiaVersion, basePath, help, iconPath, isDevUiPath, isHomePath,
    pagePath, routeOf, springBootVersion } from './paths.js';
import './arconia-console.js';
import './arconia-message.js';
import './arconia-page.js';

/**
 * The browser storage key for the navigation sections that the developer collapsed.
 */
const NAVIGATION_KEY = 'arconia-dev-ui-navigation';

function readCollapsedSections() {
    try {
        return new Set(JSON.parse(localStorage.getItem(NAVIGATION_KEY)) ?? []);
    } catch {
        return new Set();
    }
}

/**
 * Sends a request to the application when the developer comes back to the Dev UI from another
 * window, such as the IDE next to it, where they may have restarted the application. Any
 * response shows whether it was restarted, and the Dev UI then reloads. Otherwise, the screen
 * is left as it is, also when the application doesn't respond.
 */
function askTheApplication() {
    getJson('pages').catch(() => {});
}

/**
 * How long to wait, in milliseconds, for a restarted application to come back before
 * notifying the developer.
 */
const RESTART_TIMEOUT = 60000;

/**
 * The icon and label of the color scheme button in the top bar, for each choice. The button
 * shows the current choice, and a click switches to the next one.
 */
const COLOR_SCHEMES = {
    system: { icon: 'monitor', label: 'Color scheme: system. Click to use the light one.' },
    light: { icon: 'sun', label: 'Color scheme: light. Click to use the dark one.' },
    dark: { icon: 'moon', label: 'Color scheme: dark. Click to follow the system.' },
};

/**
 * The help panel, shown next to the help button of the top bar: the documentation of the Dev
 * UI, the forms to report a bug and to request a feature, which open in a new tab, and the
 * Arconia version, which those forms ask for.
 */
function renderHelp() {
    const link = (url, icon, label) => html`
        <a href=${url} target="_blank" rel="noopener noreferrer">
            <vaadin-icon src=${iconPath(icon)} aria-hidden="true"></vaadin-icon>
            <span class="title">${label}</span>
            <span class="visually-hidden">(opens in a new tab)</span>
            <vaadin-icon class="how" src=${iconPath('external-link')} aria-hidden="true"></vaadin-icon>
        </a>
    `;
    return html`
        <div class="arconia-help">
            ${link(help.documentation, 'book-open', 'Documentation')}
            ${link(help.bugReport, 'bug', 'Report a bug')}
            ${link(help.featureRequest, 'lightbulb', 'Request a feature')}
            ${arconiaVersion ? html`<span class="version">Arconia ${arconiaVersion}</span>` : nothing}
        </div>
    `;
}

/**
 * The root element of the Dev UI: the top bar, the navigation, and the area where the pages
 * are shown.
 */
class ArconiaDevUi extends ArconiaElement {

    static properties = {
        // The navigation entries, as sent by the server: pages, and sections with their pages.
        navigation: { state: true },
        failure: { state: true },
        // Whether the pages could not be loaded because the application cannot be reached.
        waiting: { state: true },
        // The current address, a new object each time the developer navigates.
        location: { state: true },
        colorScheme: { state: true },
        // Whether a restart of the application was requested and has not finished yet.
        restarting: { state: true },
        // The navigation sections that the developer collapsed.
        collapsedSections: { state: true },
    };

    constructor() {
        super();
        this.navigation = [];
        this.colorScheme = colorScheme();
        this.collapsedSections = readCollapsedSections();
        this.show(new URL(window.location.href));
        this.onNavigate = (event) => {
            const destination = new URL(event.destination.url);
            if (event.canIntercept && !event.hashChange && event.downloadRequest === null && !event.formData
                    && event.navigationType !== 'reload' && isDevUiPath(destination.pathname)
                    && (!event.destination.sameDocument || event.navigationType === 'traverse')) {
                event.intercept({ handler: () => this.show(destination) });
            }
        };
    }

    /**
     * Navigating from one page of the Dev UI to another, with a link or with the back and
     * forward buttons of the browser, shows the new page without reloading the Dev UI, which
     * would close the console and its log. The browser reports each navigation, and the Dev UI
     * handles the navigations to its own pages. A browser without that API reloads the Dev UI at
     * the new address, with the same result. A page that only rewrites its own address, as a
     * table does with its filter, is left alone. The browser reports that too, as a navigation
     * within the same document, and rendering the page again would take the focus away from the
     * field the developer is typing in.
     */
    connectedCallback() {
        super.connectedCallback();
        window.navigation?.addEventListener('navigate', this.onNavigate);
        window.addEventListener('focus', askTheApplication);
    }

    disconnectedCallback() {
        window.navigation?.removeEventListener('navigate', this.onNavigate);
        window.removeEventListener('focus', askTheApplication);
        super.disconnectedCallback();
    }

    /**
     * Shows the page at an address of the Dev UI. The start page is the overview of the
     * application.
     */
    show(location) {
        if (isHomePath(location.pathname)) {
            location = new URL(pagePath('overview'), location);
            window.history.replaceState(window.history.state, '', location);
        }
        this.location = location;
    }

    firstUpdated() {
        void this.loadPages();
    }

    /**
     * Loads the list of pages, which the navigation is built from. When the application cannot
     * be reached, for example while it is restarting, the request is retried until it succeeds.
     * Any other failure is shown to the developer, and the list is not loaded.
     */
    async loadPages() {
        for (;;) {
            try {
                this.navigation = (await getJson('pages')).navigation;
                this.failure = undefined;
                this.waiting = false;
                return;
            } catch (error) {
                this.failure = error.message;
                this.waiting = !!error.unreachable;
                if (!error.unreachable) {
                    return;
                }
                await new Promise((resolve) => { setTimeout(resolve, RETRY_DELAY); });
            }
        }
    }

    /**
     * Restarts the application. Once it is back, any request detects the restart and reloads the
     * page, so the Dev UI keeps sending requests until then. When the application doesn't come
     * back, the developer is notified after a while.
     */
    async restart() {
        this.restarting = true;
        try {
            await post('actions/restart');
        } catch (error) {
            this.restarting = false;
            tell(`Couldn't restart your application. ${error.message}`);
            return;
        }
        const deadline = Date.now() + RESTART_TIMEOUT;
        const check = async () => {
            try {
                await getJson('pages');
            } catch { /* The application is not back yet. */ }
            if (Date.now() < deadline) {
                setTimeout(check, RETRY_DELAY);
            } else {
                this.restarting = false;
                tell("Your application hasn't come back yet. Check its logs.");
            }
        };
        setTimeout(check, RETRY_DELAY);
    }

    renderPageItem(page, inSection = false) {
        return html`
            <vaadin-side-nav-item slot=${inSection ? 'children' : nothing} path=${pagePath(page.id)} ?match-nested=${page.type === 'modules'}>
                <vaadin-icon slot="prefix" src=${iconPath(page.icon)}></vaadin-icon>
                ${page.title}
            </vaadin-side-nav-item>
        `;
    }

    /**
     * A section is open until the developer collapses it, and the browser remembers that.
     * Opening a page of a collapsed section expands it again.
     */
    rememberSection(id, expanded) {
        if (expanded === !this.collapsedSections.has(id)) {
            return;
        }
        const collapsed = new Set(this.collapsedSections);
        if (expanded) {
            collapsed.delete(id);
        } else {
            collapsed.add(id);
        }
        this.collapsedSections = collapsed;
        try {
            localStorage.setItem(NAVIGATION_KEY, JSON.stringify([...collapsed]));
        } catch { /* The choice lasts until the page is closed. */ }
    }

    /**
     * A page is rendered again each time the developer navigates to it, even when it is already
     * shown, as with a link to the configuration properties under another prefix.
     */
    renderMain() {
        if (this.failure) {
            // Without the list of pages there is no page to show. The message is shown in place of
            // the page, so that the console stays at the bottom.
            return this.waiting
                ? html`<arconia-message waiting></arconia-message>`
                : html`<arconia-message error heading="The Dev UI couldn't load" text=${this.failure}></arconia-message>`;
        }
        const route = routeOf(this.location.pathname);
        return route
            ? keyed(this.location, html`<arconia-page .pageId=${route.pageId} .moduleId=${route.moduleId}></arconia-page>`)
            : html`<arconia-message not-found></arconia-message>`;
    }

    /**
     * Whether the navigation lists a page, at the top level or in a section.
     */
    hasPage(id) {
        return this.navigation.some((entry) => entry.page?.id === id || entry.pages?.some((page) => page.id === id));
    }

    render() {
        return html`
            <vaadin-app-layout>
                <vaadin-drawer-toggle slot="navbar" theme="tertiary"></vaadin-drawer-toggle>
                <a slot="navbar" class="arconia-brand" href="${basePath}/" aria-label="Arconia Dev UI home">
                    <span class="arconia-brand-logo" role="img" aria-label="Arconia"></span>
                    <span class="arconia-brand-product">Dev UI</span>
                </a>
                <span slot="navbar" class="application" title="The application this Dev UI is for">
                    <span class="name">${applicationName}</span>
                    ${applicationVersion ? html`<vaadin-badge class="aura-accent-neutral">${applicationVersion}</vaadin-badge>` : nothing}
                </span>
                ${applicationRestart ? html`
                    <vaadin-button slot="navbar" class="restart" theme="tertiary icon" ?disabled=${this.restarting}
                            aria-label="Restart the application" title="Restart the application" @click=${() => this.restart()}>
                        <vaadin-icon class=${this.restarting ? 'spinning' : ''} src=${iconPath('rotate-cw')}></vaadin-icon>
                    </vaadin-button>
                    <span slot="navbar" class="divider" aria-hidden="true"></span>
                ` : nothing}
                <vaadin-button slot="navbar" id="arconia-help" class="help" theme="tertiary icon" aria-label="Help" title="Help">
                    <vaadin-icon src=${iconPath('circle-help')}></vaadin-icon>
                </vaadin-button>
                <vaadin-popover slot="navbar" for="arconia-help" position="bottom-end" aria-label="Help">${renderHelp()}</vaadin-popover>
                <vaadin-button slot="navbar" class="color-scheme" theme="tertiary icon"
                        aria-label=${COLOR_SCHEMES[this.colorScheme].label} title=${COLOR_SCHEMES[this.colorScheme].label}
                        @click=${() => { this.colorScheme = nextColorScheme(); }}>
                    <vaadin-icon src=${iconPath(COLOR_SCHEMES[this.colorScheme].icon)}></vaadin-icon>
                </vaadin-button>
                <vaadin-side-nav slot="drawer" .location=${this.location}>
                    ${this.navigation.map((entry) => entry.section ? html`
                        <vaadin-side-nav-item ?expanded=${!this.collapsedSections.has(entry.section.id)}
                                ?holds-current=${entry.pages.some((page) => pagePath(page.id) === this.location.pathname)}
                                @expanded-changed=${(event) => this.rememberSection(entry.section.id, event.detail.value)}>
                            <vaadin-icon slot="prefix" src=${iconPath(entry.section.icon)}></vaadin-icon>
                            ${entry.section.title}
                            ${entry.pages.map((page) => this.renderPageItem(page, true))}
                        </vaadin-side-nav-item>
                    ` : this.renderPageItem(entry.page))}
                </vaadin-side-nav>
                ${springBootVersion ? html`
                    <span slot="drawer" class="platform">Spring Boot ${springBootVersion}</span>
                ` : nothing}
                <main>${this.renderMain()}</main>
                ${applicationLogs ? html`<arconia-console ?loggers=${this.hasPage('loggers') && this.location.pathname !== pagePath('loggers')}></arconia-console>` : nothing}
            </vaadin-app-layout>
        `;
    }

}

customElements.define('arconia-dev-ui', ArconiaDevUi);
