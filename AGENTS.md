# Repository guidance

- Write code, interface copy, documentation, and commit messages in English.
- Read [the product specification](docs/product-spec.md) and [security requirements](docs/security.md) before modifying behavior.
- Deliver small, independently verifiable changes. Record Android version and device model when reporting on-device behavior.
- Keep rule evaluation independent of Android UI. Test time boundaries with an injected clock and test permission changes and enforcement on a device.
- Treat usage data and app selections as sensitive. Use synthetic fixtures and avoid including user data in logs, screenshots, or issue reports.
- Keep tokens, environment files, signing material, and machine-specific settings outside Git. Never embed a credential in the Android application or expose one in commands, diagnostics, or CI output.
- Review staged paths and content before committing. Verify that credentials and local configuration remain untracked. Document exact build and test commands when an Android module is added.
