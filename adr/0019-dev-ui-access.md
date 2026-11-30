# 19. Dev UI access

Date: 2026-03-31

## Status

Accepted

## Context

The Dev UI shows what should not leave the machine of the developer: configuration, logs, stack traces. It can also change the running application, for example by restarting it. Its requests never reach the security of the application (see [18. Dev UI server](0018-dev-ui-server.md)), so nothing protects it unless the Dev UI does.

A web server listens on every network interface by default, so any machine on the same network can reach an application running on a development machine. So can any web page open in the browser of the developer, with requests sent across sites or through a host name that the page points at the local machine (DNS rebinding).

## Decision

The Dev UI has no login, and none is planned. It is a development tool that only works on the machine of the developer, and its purpose is a better experience in the inner development loop. A login, or a token to copy from the log, would add a step each time the developer opens it, for something that never leaves their machine.

What protects the Dev UI is where a request comes from. It checks that itself and doesn't change how the application listens for requests, because it observes the application and leaves how it runs alone.

The Dev UI only accepts requests that come from the local machine and are addressed to it by one of its local names. That keeps out the other machines on the network, and the web pages that reach the local machine through a host name they control.

A page of another website, open in the browser of the developer, can also send requests to the local machine. So a request sent by a page must come from a page of the Dev UI itself, which also rules out the pages of another application on the same machine. The Dev UI checks this itself and doesn't rely on the browser to withhold the response, because the application can allow other websites to read its responses, and that permission would cover the Dev UI too. Other websites cannot show the Dev UI inside a frame.

A request that changes something, such as restarting the application, must also carry a mark that only a script of the Dev UI can add. That covers a request for which the browser doesn't name the page that sent it. What an action receives comes from the browser, so every action validates it.

A request that was passed on by a proxy doesn't count as local, even when the proxy runs on the local machine, because whoever sent it could be anywhere. Where a request comes from is read from its connection, never from the headers a proxy adds, since anyone can set those.

None of this can be configured, so no setting can open the Dev UI to anyone but the developer. An application that runs in a container or in a remote development environment is not supported. Settings for those cases can be added later without breaking anything, while removing one could not.

The welcome page and the error pages follow the same rules, because the page for a failed request shows its stack trace.

A sensitive value, such as a password in the configuration, is sent to the browser with the rest of its page and hidden on screen until the developer asks to see it. Fetching it only at that moment would protect nothing more, since whoever can read a page can ask for the value too. Hiding it is for someone looking at the screen, a screenshot, or a shared screen.

## Consequences

Anyone on the development machine can use the Dev UI, without a login, and so can any program running there. That includes the other users of a machine that several people share.

An application reached through a published port of a container, or through the host name of a remote development environment, has no Dev UI. Port forwarding that connects to the local address on the side of the application, as SSH does, still works.

Only the names of the local machine itself are accepted: `localhost`, `127.0.0.1`, and `::1`. Another name that points at the local machine, such as `acme.localhost`, is rejected. An application that resolves its tenants from subdomains is opened at such names, and its Dev UI is still at `localhost`.

A developer cannot reach the Dev UI through their own proxy on the local machine when it adds forwarded headers. Something on the local machine that passes requests on without marking them, as a plain TCP forwarder does, cannot be told apart from the developer, and the Dev UI cannot help with that.

Every action that changes the application goes through the same checks, so adding one doesn't reopen the question of who may ask for it. The same holds for a future way into the Dev UI for tools other than a browser.
