# Contributing to FM Flasher

Build and test using the Gradle Wrapper at the repository root. See the [README](README.md#development) for the SDK, commands, and test layout.

## Reporting a problem

Include the app version, Android version, USB device model, firmware version if displayed, the selected slot or cartridge type, and the steps and error message. Say whether it occurred on physical hardware or in a test environment. Redact serial numbers, personal paths, and other identifying data. Synthetic or redistributable test files are sufficient for most reports.

## Submitting a change

Keep a pull request focused on one problem. Explain the behavior before and after the change. Include the commands you ran and their results. For USB or flashing changes, describe the hardware tested and distinguish it from fake-USB coverage. For visual changes, include a screenshot when it helps the reviewer.

AI assistance is welcome. When it materially contributed, describe its scope in the PR and how you checked the output. A reviewer should be able to tell which behavior was exercised and which assumptions still need real-device testing.

Code and documentation contributions follow the repository's [GPLv3 license](LICENSE.txt). Keep upstream notices and identify the source and terms of imported code and assets.
