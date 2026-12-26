# Engineering instructions

- Preserve main and the original public Facer design; isolate experiments in branches.
- Use declarative WFF XML for the watch face. Do not add executable code to its package.
- Verify official WFF schemas and version requirements before introducing attributes.
- Keep changes atomic; distinguish build, installation, activation and rendering tests.
- Never claim a test passed without evidence. Record device, OS, WFF version and results.
- Use concise file headers where useful and logical section comments explaining intent and constraints, not obvious syntax. Keep literal XML text free of unintended whitespace.
- Never commit credentials, signing keys or local SDK paths.
- Provide separate English GitHub Desktop Summary and Description fields; use imperative Conventional Commit titles when appropriate.
- Do not substitute fixed coordinates or fictitious solar values for automatic local data.
