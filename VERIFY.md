# Verifying a PylaAndroid release

Use a current GitHub CLI and sign in with `gh auth login`. Download the release APK, not the unsigned CI artifact. In the directory containing the file, run:

```sh
gh attestation verify PylaAndroid-vX.Y.Z.apk -R Fetzi672/PylaAndroid
```

Replace `vX.Y.Z` with the actual tag. For a specific source revision, independently confirm its full commit SHA on main and run the stricter command below. Replace both placeholders:

```sh
gh attestation verify PylaAndroid-vX.Y.Z.apk -R Fetzi672/PylaAndroid \
  --source-digest FULL_COMMIT_SHA --source-ref refs/tags/vX.Y.Z \
  --signer-workflow Fetzi672/PylaAndroid/.github/workflows/release.yml \
  --deny-self-hosted-runners
```

Reject a download if verification fails. A successful check links the exact signed APK to the workflow and source revision; it is not a security review or a guarantee of byte-for-byte reproducibility. Local builds and previously distributed APKs are not covered retroactively.

## Maintainers

Protect main, version tags and the release environment. Only allow trusted version tags in that environment and require approval before signing. Pin the public certificate digest in the workflow. Store `RELEASE_KEYSTORE_B64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD` and `RELEASE_KEY_ALIAS` only as release environment secrets. Never commit signing material.

While private, the owner can run a signing rehearsal via workflow_dispatch on main only after temporarily allowing main in the release environment. Remove that exception immediately after testing. No signed APK is uploaded, no attestation is attempted and no draft is created during a rehearsal. Private tag pushes do not release.

For a public repository, an owner-pushed `vX.Y.Z` tag must point to the current main commit and match the app version. Tests, lint and the unsigned release build run without the signing key. A separate runner signs the APK and generates SLSA provenance. The draft job verifies the signed APK before creating a draft. Review and verify the actual draft download before publishing; never replace the APK with a local build. Do not publish manually assembled releases.
