import { html, nothing } from 'lit';
import { ArconiaElement } from './arconia-element.js';
import { UNREACHABLE, WAITING_HEADING } from './api.js';
import { basePath } from './paths.js';

/**
 * A message shown in place of content: nothing to show, something not found, or a failure.
 * A plain message has no panel and no icon, and is meant for something shown only briefly. A
 * waiting message shows that the application cannot be reached and that the request is being
 * retried. A not-found message shows that there is no page at the address, either because
 * the address cannot be a page address or because the application has no page there.
 * <p>
 * A message with a heading replaces a whole page, so its heading is the page heading.
 */
class ArconiaMessage extends ArconiaElement {

    static properties = {
        heading: { type: String },
        text: { type: String },
        error: { type: Boolean, reflect: true },
        plain: { type: Boolean, reflect: true },
        waiting: { type: Boolean },
        notFound: { type: Boolean, attribute: 'not-found' },
    };

    render() {
        if (this.waiting) {
            return html`<h1>${WAITING_HEADING}</h1><p>${UNREACHABLE} Trying again...</p>`;
        }
        if (this.notFound) {
            return html`<h1>Page not found</h1><p>There's no page at this address. <a href="${basePath}/">Go to the Overview</a></p>`;
        }
        return html`
            ${this.heading ? html`<h1>${this.heading}</h1>` : nothing}
            <p>${this.text}</p>
        `;
    }

}

customElements.define('arconia-message', ArconiaMessage);
