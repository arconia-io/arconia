/**
 * The only script of the error pages: the button that copies the stack trace of a failed
 * request. The pages are complete without it. The button is hidden until this script runs,
 * and stays hidden when the browser doesn't give access to the clipboard. When the browser
 * refuses to copy, the stack trace is selected, so that the developer can copy it.
 */
const button = document.querySelector('.trace > .copy');

if (button && navigator.clipboard) {
    const label = button.getAttribute('aria-label');
    button.hidden = false;
    button.addEventListener('click', async () => {
        // When the stack trace is available in two orders, the visible one is copied.
        const trace = [...document.querySelectorAll('.trace > pre')].find((pre) => pre.offsetParent);
        try {
            await navigator.clipboard.writeText(trace.textContent);
        } catch {
            window.getSelection().selectAllChildren(trace);
            return;
        }
        button.classList.add('copied');
        button.setAttribute('aria-label', 'Copied');
        setTimeout(() => {
            button.classList.remove('copied');
            button.setAttribute('aria-label', label);
        }, 2000);
    });
}
