import { html, nothing } from 'lit';
import { ArconiaElement } from './arconia-element.js';
import '@vaadin/badge';
import './arconia-cards-page.js';

/**
 * Shows the overview of the application, the start page of the Dev UI: the identity of the
 * application and its key facts at the top, set apart from the rest, followed by the details
 * as cards. The cards hold lists of facts, so they are wide, and come in the order sent by
 * the server, row by row: two in a row on a laptop, more on a larger screen.
 */
class ArconiaOverviewPage extends ArconiaElement {

    static properties = {
        page: { attribute: false },
    };

    render() {
        const application = this.page.application;
        return html`
            <section class="summary" aria-label="Summary">
                <div class="identity">
                    <h2>
                        ${application.name}
                        ${application.version ? html`<vaadin-badge>${application.version}</vaadin-badge>` : nothing}
                    </h2>
                    <p>Started at ${application.startedAt}</p>
                </div>
                <dl>
                    ${application.facts.map((fact) => html`<div><dt>${fact.label}</dt><dd>${fact.value}</dd></div>`)}
                </dl>
            </section>
            <arconia-cards-page class="wide" .cards=${this.page.cards}></arconia-cards-page>
        `;
    }

}

customElements.define('arconia-overview-page', ArconiaOverviewPage);
