import { html, nothing } from 'lit';
import '@vaadin/button';
import '@vaadin/icon';
import '@vaadin/popover';
import { iconPath, propertiesPath } from './paths.js';

/**
 * The links to read more about a module or a card, as small links with an icon: its
 * documentation, which opens in a new tab, and its configuration properties. They are the
 * same in the footer of a card and above the pages of a module.
 *
 * @param subject the module or the card, for its title, its documentation and the prefix of
 * its properties
 */
export function aboutLinks(subject) {
    return html`
        ${subject.documentation ? html`
            <a class="about" href=${subject.documentation} target="_blank" rel="noopener noreferrer"
                    title="Documentation" aria-label="Documentation of ${subject.title} (opens in a new tab)">
                <vaadin-icon src=${iconPath('book-open')} aria-hidden="true"></vaadin-icon>
            </a>
        ` : nothing}
        ${subject.propertiesPrefix ? html`
            <a class="about" href=${propertiesPath(subject.propertiesPrefix)}
                    title="Properties" aria-label="Properties of ${subject.title}">
                <vaadin-icon src=${iconPath('sliders-horizontal')} aria-hidden="true"></vaadin-icon>
            </a>
        ` : nothing}
    `;
}

/**
 * The button that shows the versions of the libraries of a module. Few developers need them,
 * so they are hidden by default and shown next to the button on request. It is the same on
 * the card of a module and above its pages.
 *
 * @param module the module, for its identifier, its title and its libraries
 * @param position where the versions are shown, relative to the button
 */
export function versionsButton(module, position) {
    const id = `versions-of-${module.id}`;
    const libraries = module.libraries ?? [];
    return html`
        <vaadin-button id=${id} class="versions" theme="tertiary icon" aria-label="Versions of ${module.title}" title="Versions">
            <vaadin-icon src=${iconPath('info')}></vaadin-icon>
        </vaadin-button>
        <vaadin-popover for=${id} position=${position} aria-label="Versions of ${module.title}">
            <dl class="arconia-versions">
                ${libraries.map((library) => html`<div><dt>${library.name}</dt><dd>${library.version ?? '—'}</dd></div>`)}
            </dl>
        </vaadin-popover>
    `;
}
