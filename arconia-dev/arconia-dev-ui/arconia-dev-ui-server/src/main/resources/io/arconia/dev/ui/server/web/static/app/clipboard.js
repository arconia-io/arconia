import { tell } from './notice.js';

/**
 * Copies a text and sets the "copied" state of the element that requested it for a moment,
 * so that its button can show it. When the browser refuses, the developer is told.
 */
export async function copyText(element, text) {
    try {
        await navigator.clipboard.writeText(text);
        element.copied = true;
        clearTimeout(element.copiedTimer);
        element.copiedTimer = setTimeout(() => { element.copied = false; }, 2000);
    } catch {
        tell("Couldn't copy. Your browser didn't allow access to the clipboard.");
    }
}
