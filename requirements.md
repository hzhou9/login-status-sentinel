# Android Login Status Sentinel — Requirements

## Goal
Build a lightweight Android utility that monitors the login state published by `https://wc.policyagentai.com/login-status` and provides an unmistakable local alert (sound + vibration) whenever the remote service reports a `logged_out` state. The alert must persist until the user explicitly acknowledges it inside the app.

## Functional Requirements
- **Polling cadence**: Execute an HTTP GET request to the endpoint every 60 seconds, even while the app is in the background or the screen is off. First request fires immediately after launch.
- **Response handling**: Parse the JSON payload and extract `data.state`, `data.notify_type`, and `data.updated_at`. Treat missing or malformed fields as an error and surface the same alert flow as `logged_out`.
- **State interpretation**:
  - `logged_in` (`notify_type: 1003`): Clear any active alerts and display the updated timestamp on the status screen.
  - `logged_out` (`notify_type: 1004`): Trigger the alert workflow described below.
- **Alert workflow**:
  - Start a looping alarm sound at high volume and continuous vibration as soon as `logged_out` is detected.
  - Present a full-screen alert (Activity or high-priority notification) that shows the last known `updated_at`, current state, and a prominent “Acknowledge” button.
  - Alerts persist across screen locks; vibration and alarm continue until the user acknowledges from within the app.
  - After acknowledgement, automatically resume polling and wait for the next state change.
- **Manual controls**: Provide a visible “Refresh now” button and status indicator (last polled time, last response code) so users can confirm connectivity.

## Background Execution & Reliability
- Implement polling inside a foreground service with an ongoing notification to survive Doze and background restrictions on Android 12+.
- Reconnect automatically after network errors; retry with exponential backoff but never stop polling entirely.

## Configuration
- Endpoint URL default: `https://wc.policyagentai.com/login-status`; allow overriding via an in-app settings screen for staging.
- Allow optional custom alarm sound selection from device media; persist choice across sessions.
- Store user preferences using encrypted shared preferences where possible; no credentials are required.

## Acceptance Criteria
1. Device receives a `logged_out` payload while the app is backgrounded → alarm + vibration start within 5 seconds, alert screen is accessible, and they persist until acknowledgement.
2. Receiving a subsequent `logged_in` payload stops active alerts automatically.
3. Network failure (e.g., 500 response) triggers an alert, records the error, and resumes polling after at most 60 seconds.
