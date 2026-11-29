# Privacy And Security Review

### Data Privacy And Permissions

Budgeteer Requests only `INTERNET`, a normal permission given when installed. it gets no location, storage access, contacts or camera, none of the transactions or budget ever leave the device, the only network request is for GBP exchange rate downloading which doesn't send user data, these follow the principle of least privilege.

### Storage And Transmission Security

Data is stored in private Room and DataStore(it’s main tradeoff being that it’s not encrypted), it’s excluded from backups. Traffic uses HTTPS and cleartext is blocked by using the network security config

### Compliance Assessment and Remediation

| Guidelines Met | How Budgeteer Meets It |
|---|---|
| Minimize Permissions | Only `INTERNET` |
| Minimize Data | No ads or accounts, data is local |
| App-Specific Data | Data uses private storage within the app |
| Communicate Securely | Only HTTPS, cleartext is blocked |
| Data collection and sharing | no collected data from user or shared data |
| Backups | Backups are disabled to minimize data |
| Validate input| API responses are checked using `validate()`. Amounts are checked using `amountInputError()`, notes get wiped using `sanitiseNote()`, this also limits notes to 200 characters|

| Gaps/Trade Offs | Risk | Potential Action |
|---|---|---|
| Room and Datastore not encrypted | Readable on a hacked device | Encrypt room using SQLCipher and DataStore using Tink. Could store keys in android keystore |
| No certificate pinning | A hacked certificate could intercept the exchange rate download | Add a pin set with backup pins |
| No in app lock | Anyone with access to the phone can see the expenses | Add a pin or biometric lock |
| No feedback or contact form for vulnerabilities | Potential problems cant be reported | Add a feedback form or vulnerability disclosure process |
| Backups disabled | Expenses could be lost on a new phone | Allow cloud backup or give an export option |
| No privacy policy | Required by Google Play | Write a privacy policy |


### Reference 
Android Developers (2025) Design for Safety | App quality. Available at: https://developer.android.com/quality/privacy-and-security (Accessed: 29 November 2026).
