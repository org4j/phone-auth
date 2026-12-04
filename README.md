# phone-auth

Sign-up, sign-in and sign-out by phone for any module, behind one interface: one-time codes,
passwords, sessions bound to the phone's DPoP key, and single-use tickets a token server exchanges
for tokens. Being extracted from org4j's `customer` service; nothing is released yet.

```groovy
implementation libs.phoneAuth
```

## The interface

`PhoneAuth`, with plain values and no HTTP: each app maps its own API contract onto it.

| Operation | What it does |
|---|---|
| request and verify a code | a code through the provider its assurance names; a right code gives a single-use step token |
| sign up | an account at level 1 with an Argon2id password and the consents given |
| sign in | a session on this phone at the level its code proves, and a 60-second ticket |
| sign out | ends this phone's session |
| change, recover the password | with a code; a session at least as high as the account's highest level |
| change the language, delete the account, withdraw consent | the same level rule |
| take a ticket, check a refresh | for the token server, before it issues or refreshes tokens |

## Seams

| Seam | The app gives |
|---|---|
| `CodeChannel` | one per SMS provider: sends a code |
| `Assurance` | a session's level, and whether a recovery's proof is enough; by default level 1 |

Everything else is a setting: consents, texts, password and lockout rules, test numbers.

## Data

The account (credentials only), its phones, sessions, consents and request ids live in the app's
own schema: its changelog includes this library's. Codes, step tokens and tickets live in Valkey.
The app links its own data to the account's id, and hears of what happens through events.
