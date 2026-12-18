# phone-auth

Sign-up, sign-in and sign-out by phone number for any module, behind one interface: one-time codes,
passwords, sessions bound to the device's DPoP key, and single-use tickets a token server exchanges
for tokens. Being extracted from org4j's `user` service; nothing is released yet.

```groovy
implementation libs.phoneAuth
```

## The interface

`PhoneAuth`, with plain values and no HTTP: each app maps its own API contract onto it.

| Operation | What it does |
|---|---|
| request and verify a code | a code through the provider its assurance names; a right code gives a single-use flow token |
| sign up | a user at level 1 with an Argon2id password and the consents given |
| sign in | a session on this device at the level its code proves, and a 60-second ticket |
| sign out | ends this device's session |
| update the password | with a code and the current one; a session at least as high as the user's highest level |
| recover the password | with a code, when the app's `Assurance` finds the proof enough for the user's highest level; a session on this device follows |
| update the language | from any session |
| close the user | the level rule, a code and the password. The user closes for withdrawn consent and its number is free |
| redeem a ticket, verify a refresh | for the token server, before it issues or refreshes tokens |

A refusal is a `GeneralException`: a wrong, expired or too frequent code and a bad flow token come as
the otp library's own errors (`OTP_…`, `FLOW_TOKEN_INVALID`), with their status and messages; the rest as
`PhoneAuthExceptionStatus`.

The app's own work goes through two more services, so it never writes this library's tables:

| Service | What the app does with it |
|---|---|
| `AuthUserService` | find an open user (its language and highest level), close it for a reason |
| `AuthSessionService` | find an open session by id, by user and key, or by key; end one device's session or all of a user's; raise a session's level |
| `AuthDeviceService` | find a user's device and its DPoP key |
| `AuthConsentService` | record a consent |

## Seams

| Seam | The app gives |
|---|---|
| `CodeChannel` | one per SMS provider: sends a code |
| `Assurance` | a session's level, and whether a recovery's proof is enough; by default level 1 |

The app replaces `PhoneAuth` or any of the four services by declaring its own bean.

Everything else is a setting: consents, texts, password and lockout rules, test numbers.

## Data

The user (credentials only), its devices, sessions, consents and request ids live in the app's
own schema: its changelog includes this library's. Codes, flow tokens and tickets live in Valkey.
The app links its own data to the user's id.

The app writes these tables only through the services above. Its own queries may join these
columns, read-only:

| Table | Columns |
|---|---|
| `users` | `id`, `language`, `created_at`, `closed_at` |
| `device` | `id`, `user_id`, `key_thumbprint`, `created_at` |
| `session` | `user_id`, `device_id`, `level`, `ended_at` |

## Events

Published as each change is made: `SignedUp`, `SignedIn`, `SignedOut`, `PasswordChanged`,
`SignInLocked`, `UserClosed`, `SessionEnded` and `LevelRaised`. A change made inside the app's
own transaction is published before that transaction commits: a listener that must act only after
the commit uses `@TransactionalEventListener`. The app sends its own messages from them, such as an
alert after a sign-in. With scheduling on (`@EnableScheduling`), request ids older than
their lifetime are forgotten every hour.
