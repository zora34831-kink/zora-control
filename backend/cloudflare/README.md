# ZORA CONTROL pairing backend

Cloudflare Worker + Durable Objects for short-lived, owner-approved device pairing.

## What is implemented
- Creates a six-digit pairing code with a five-minute expiry.
- Controller submits the code and a display name.
- ZORA AGENT must explicitly approve the pending request.
- Controller receives a session token only after approval.
- Either side can cancel the pairing room.
- Pairing codes and tokens are never intended to be displayed in logs.

## Deploy
1. Install Wrangler and authenticate with your own Cloudflare account.
2. From this folder run `npx wrangler deploy`.
3. Save the deployed Worker URL as the API base URL in both Android apps.

No Cloudflare account secret belongs in GitHub source or chat.

## API
- `POST /v1/pair/create` -> `{ room, code, agentToken, expiresInSeconds }`
- `POST /v1/pair/request` -> `{ room, code, controllerName }` -> `{ status, controlToken }`
- `POST /v1/pair/approve` -> `{ room, agentToken, approved: true|false }`
- `POST /v1/pair/status` -> `{ room, controlToken }` -> status and session token after approval
- `POST /v1/pair/cancel` -> room plus either agentToken or controlToken

The next Android integration step must keep agent approval visible, show the paired controller name, and provide an unpair/revoke action. This first backend slice only handles pairing; it does not send remote commands or stream camera media.
