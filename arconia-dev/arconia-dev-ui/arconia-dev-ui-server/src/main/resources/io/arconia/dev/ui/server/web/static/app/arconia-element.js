import { LitElement } from 'lit';

/**
 * The base class of the Dev UI elements.
 * <p>
 * An element renders into the page itself, without a shadow root, so that the theme of the
 * Dev UI applies to the Vaadin components it contains. The theme is a stylesheet of the page,
 * and page stylesheets don't reach inside a shadow root. The styles of the elements are in
 * app.css, where each rule starts with the name of its element.
 */
export class ArconiaElement extends LitElement {

    createRenderRoot() {
        return this;
    }

}
