import { Notification } from '@vaadin/notification';

/**
 * How long, in milliseconds, a notice stays on screen.
 */
const NOTICE_DURATION = 6000;

/**
 * Shows the developer a notice about something that happened. The notice disappears on its
 * own. It is shown at the top of the window, clear of the console at the bottom, where the
 * developer looks for the effect of the action. The stylesheet gives notices their own color,
 * so that they stand out from the page.
 */
export function tell(notice) {
    Notification.show(notice, { position: 'top-center', duration: NOTICE_DURATION });
}
