/**
 * The values the server passes to the frontend, as attributes of the root element of the Dev
 * UI.
 */
const root = document.querySelector('arconia-dev-ui');

/**
 * The path the Dev UI is served at, including the context path of the application.
 */
export const basePath = root.getAttribute('base-path');

/**
 * The path the icons are served at.
 */
const iconsPath = root.getAttribute('icons-path');

/**
 * The name of the application the Dev UI belongs to, and its version when it is known.
 */
export const applicationName = root.getAttribute('application-name');
export const applicationVersion = root.getAttribute('application-version');

/**
 * When the application started, as reported by the server. The value changes when the
 * application is restarted.
 */
export const applicationStartedAt = root.getAttribute('application-started-at');

/**
 * Whether the logs of the application are captured, in which case the Dev UI has a console.
 */
export const applicationLogs = root.getAttribute('application-logs') === 'true';

/**
 * Whether the application can be restarted from the Dev UI.
 */
export const applicationRestart = root.getAttribute('application-restart') === 'true';

/**
 * The version of Spring Boot the application runs on.
 */
export const springBootVersion = root.getAttribute('spring-boot-version');

/**
 * The version of Arconia the application runs on, when it is known.
 */
export const arconiaVersion = root.getAttribute('arconia-version');

/**
 * Where to find help: the documentation of the Dev UI, and the forms to report a bug and to
 * request a feature.
 */
export const help = {
    documentation: root.getAttribute('documentation'),
    bugReport: root.getAttribute('bug-report'),
    featureRequest: root.getAttribute('feature-request'),
};

/**
 * The path of an icon, given its name in the icon set.
 */
export function iconPath(name) {
    return `${iconsPath}${name}.svg`;
}

/**
 * The path the pages of the Dev UI start with.
 */
const pagesPath = `${basePath}/pages/`;

/**
 * The path of a page of the Dev UI.
 */
export function pagePath(id) {
    return `${pagesPath}${id}`;
}

/**
 * Whether a path is the start path of the Dev UI.
 */
export function isHomePath(path) {
    return path === basePath || path === `${basePath}/`;
}

/**
 * Whether the server serves the Dev UI at a path: its start path, or the path of a page. Any
 * other path is answered as not found.
 */
export function isDevUiPath(path) {
    return isHomePath(path) || path.startsWith(pagesPath);
}

/**
 * The identifier of the page that shows the modules.
 */
const MODULES_PAGE = 'modules';

/**
 * The path of a module page, which is under the path of the Modules page.
 */
export function modulePagePath(moduleId, pageId) {
    return `${pagesPath}${MODULES_PAGE}/${moduleId}/${pageId}`;
}

const NAME = /^[a-z0-9-]+$/;

/**
 * The route for a path: a page, with its identifier, or a module page, with the identifier
 * of the module and its own. It is undefined when the path is neither.
 */
export function routeOf(path) {
    if (!path.startsWith(pagesPath)) {
        return undefined;
    }
    const names = path.slice(pagesPath.length).split('/');
    if (!names.every((name) => NAME.test(name))) {
        return undefined;
    }
    if (names.length === 1) {
        return { pageId: names[0] };
    }
    return names[0] === MODULES_PAGE && names.length === 3 ? { moduleId: names[1], pageId: names[2] } : undefined;
}

/**
 * The API path of a page, relative to the path of the API: a page of the Dev UI, or a page
 * of a module.
 */
export function pageApiPath(pageId, moduleId) {
    return moduleId
        ? `modules/${encodeURIComponent(moduleId)}/pages/${encodeURIComponent(pageId)}`
        : `pages/${encodeURIComponent(pageId)}`;
}

/**
 * The API path that runs the module action with the given name.
 */
export function moduleActionApiPath(moduleId, action) {
    return `modules/${encodeURIComponent(moduleId)}/actions/${encodeURIComponent(action)}`;
}

/**
 * The name of the query parameter that holds the filter text of a table page.
 */
export const FILTER_PARAMETER = 'filter';

/**
 * The path of the Properties page, filtered to the properties under the given prefix. The
 * dot at the end of the prefix excludes properties whose name only starts the same way, as
 * "mongodb-atlas" does for "mongodb".
 */
export function propertiesPath(prefix) {
    const filter = prefix.endsWith('.') ? prefix : `${prefix}.`;
    return `${pagePath('properties')}?${FILTER_PARAMETER}=${encodeURIComponent(filter)}`;
}

/**
 * The API address of a log. A log is identified by the API path of its page, the identifier
 * of its card and the label of its item.
 */
export function logPath(apiPath, cardId, itemLabel) {
    const query = new URLSearchParams({ card: cardId, item: itemLabel });
    return `${basePath}/api/${apiPath}/logs?${query}`;
}
