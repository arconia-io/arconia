import { applicationStartedAt, basePath } from './paths.js';

/**
 * The response header of the API that holds the start time of the application.
 */
const STARTED_AT_HEADER = 'Arconia-Dev-UI-Started-At';

/**
 * How long to wait, in milliseconds, before retrying when the application cannot be reached,
 * for example while it is restarting.
 */
export const RETRY_DELAY = 1500;

/**
 * The texts the Dev UI shows when the application cannot be reached, and while it waits for it.
 */
export const UNREACHABLE = "Can't reach your application. It may be restarting.";
export const WAITING_HEADING = 'Waiting for the application';

/**
 * Sends a request to the API of the Dev UI. When the request fails, the error carries the
 * message reported by the server and the status of the response. When the application cannot
 * be reached at all, for example while it is restarting, the error has its "unreachable"
 * property set, so that the caller can retry.
 */
async function request(path, options) {
    let response;
    try {
        response = await fetch(`${basePath}/api/${path}`, options);
    } catch {
        throw unreachable();
    }
    await reloadIfRestarted(response);
    if (!response.ok) {
        throw Object.assign(new Error(await errorMessage(response)), { status: response.status });
    }
    return response;
}

/**
 * Reads JSON from the API of the Dev UI.
 */
export async function getJson(path) {
    return (await request(path, { headers: { Accept: 'application/json' } })).json();
}

/**
 * Sends a request that changes the application, such as restarting it, with an optional JSON
 * body. The request carries the header that proves to the server that it comes from the Dev
 * UI itself. Errors are reported in the same way as for reading.
 */
export async function post(path, content) {
    const headers = { Accept: 'application/json', 'Arconia-Dev-UI': '1' };
    if (content !== undefined) {
        headers['Content-Type'] = 'application/json';
    }
    await request(path, { method: 'POST', headers, body: content === undefined ? undefined : JSON.stringify(content) });
}

/**
 * A restarted application may have different pages, a different version, and different
 * content than the application this page was loaded from. So the page is reloaded at the same
 * address, and the request that detected the restart never completes.
 */
function reloadIfRestarted(response) {
    const startedAt = response.headers.get(STARTED_AT_HEADER);
    if (!startedAt || startedAt === applicationStartedAt) {
        return Promise.resolve();
    }
    location.reload();
    return new Promise(() => {});
}

function unreachable() {
    const error = new Error(UNREACHABLE);
    error.unreachable = true;
    return error;
}

async function errorMessage(response) {
    try {
        const body = await response.json();
        if (body?.error?.message) {
            return body.error.message;
        }
    } catch {
        // The response is not an error of the Dev UI API.
    }
    return `The request failed with status ${response.status}`;
}
