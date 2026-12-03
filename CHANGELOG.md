# [2.0.0](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.2.0...2.0.0) (2026-12-03)


* feat!: upgrade jtoon to 3.0.2 and require APIM 4.15 ([3af43f3](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/3af43f39ca619fa88b8e0e94270e3fa9919acbf1))


### BREAKING CHANGES

* the policy requires APIM 4.15 or later. The
lengthMarker option is deprecated and ignored, and TOON array headers
using a length marker ([#N]) are rejected in strict decoding mode.

APIM-16840

# [1.2.0](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.1.0...1.2.0) (2026-12-03)


### Bug Fixes

* bound JSON nesting depth before TOON encoding ([e070d07](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/e070d07379ef83a8d2f4e9b3eb4817adaeff09d0))


### Features

* accept maxNestingDepth for JSON to TOON encoding ([f424388](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/f424388fa3cd33d192462f52077bf7317f2fdb1a))

# [1.1.0](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.0.2...1.1.0) (2026-12-03)


### Bug Fixes

* bound decoded TOON depth and clamp maxNestingDepth ([9849a25](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/9849a253ac6bf81312e5e14401629bd6419838de))
* cap nesting depth at 256 and cover arrays and the message path ([f817b14](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/f817b14962388e15eaad8cac1a98d31ba275bce4))
* limit TOON nesting depth before decoding ([3e790fe](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/3e790fe2cc1091a497afbe484ecdc11b6782c31c))


### Features

* make TOON max nesting depth configurable ([b862c8c](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/b862c8cf8edf17168bb629a49ecb846d0479a1c1))

## [1.0.2](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.0.1...1.0.2) (2026-05-21)


### Bug Fixes

* **deps:** Excluding jackson-core deps to fix security vulnerabilities ([37d6d8c](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/37d6d8cc139df95aea18717338956a36af8ad792))

## [1.0.1](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.0.0...1.0.1) (2026-02-02)


### Bug Fixes

* add Apache License 2.0 to LICENSE.txt ([e02a7fa](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/e02a7faf83c94efb534ef96faade97e98a802c56))

# 1.0.0 (2026-01-28)


### Bug Fixes

* add license headers to policy and test files ([232abc6](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/232abc63c1fb6eb1f7b6da621fdcc146053f7265))
* add PUBLISH and SUBSCRIBE to http_message in plugin.properties and update README ([c89d6ec](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/c89d6ec05bd3060418fffa5372bb868b2cb1fd3f))
* change groupId to io.gravitee ([4d5d203](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/4d5d2031f3eddf049258cfd9dcf62dbc49cbae25))
* enforce additionalProperties constraint in schema-form.json ([2bc7825](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/2bc782515912df67b7e6f76fb7a5241b10535657))
* remove unused jackson-databind dependency from pom.xml ([37927ff](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/37927ffcf48d5c4bca71355553fee642695b92f7))
* update documentation references and improve configuration types in JsonToToonPolicy ([a4e4be1](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/a4e4be1e9d82deeeef48acbf533e873e0b6cbd6e))
* update usage examples and configuration options in documentation for json-to-toon policy ([6684fd1](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/6684fd1363d10071ba52e6562da195235f416bae))


### Features

* add CONTENT_TYPE ([8d9b120](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/8d9b120c4627ada7a4ed158c02486d0d31671e1d))
* impl json to toon and toon to json policy ([7da016f](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/7da016f9277e6ea9c182bff5f49418ad702e13c0))

# [1.0.0-alpha.2](https://github.com/gravitee-io/gravitee-policy-json-to-toon/compare/1.0.0-alpha.1...1.0.0-alpha.2) (2026-01-19)


### Bug Fixes

* change groupId to io.gravitee ([48d9851](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/48d9851fcca7d3581c076a634b537846a8191512))

# 1.0.0-alpha.1 (2026-01-19)


### Features

* add CONTENT_TYPE ([74a14f4](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/74a14f47b0ca6d03996195551f12eef0d6348788))
* impl json to toon and toon to json policy ([c96f0c5](https://github.com/gravitee-io/gravitee-policy-json-to-toon/commit/c96f0c5f2cf68caa8a496e558b46ed869f1c0019))
