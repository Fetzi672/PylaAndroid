# Android 13 device test summary

These observations come from a development build of the app, before release packaging. They do not certify the signed APK or unattended play.

## Session with automatic brawler selection off

- Round 4 required a reconnect after an inactivity warning.
- Rounds 5 through 9 each reached the match, defeat and ranked result screens without another disconnect. The next match started automatically. The interval from the fifth start request to the tenth was 8 minutes and 45 seconds. There were no manual game inputs.
- Input requests in the diagnostic log are not proof that movement, attacks or abilities had the intended effect in each round.

## Limitations

Two separate attempts with automatic selection enabled stopped before the first match because the brawler could not be verified. Select the brawler manually and disable **Auto-pick brawler** if this occurs. The run did not establish 30 minutes without an inactivity interruption or test the optional MP4 recorder.

See [known issues](KNOWN_ISSUES.md) and [diagnostic reporting](DIAGNOSTICS.md). Do not include private device identifiers when sharing a report.
