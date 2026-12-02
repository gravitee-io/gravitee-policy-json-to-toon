The `{{ .Plugin.ID }}` policy provides a powerful and flexible way to convert data between JSON and TOON formats. Below are examples of how to configure the policy.

### JSON to TOON Conversion

When converting from JSON to TOON, you can customize the output format using the following options:

**Example Configuration (JSON to TOON):**

```json
{
  "conversion": "JSON_TO_TOON",
  "indent": 2,
  "delimiter": "COMMA",
  "flatten": "NONE"
}
```

### TOON to JSON Conversion

When converting from TOON to JSON, you can control how the data is parsed and formatted:

```json
{
  "conversion": "TOON_TO_JSON",
  "strict": true,
  "expandPaths": "OFF",
  "prettyPrint": true
}
```

A TOON document nested deeper than `maxNestingDepth` indentation levels (256 by default) is rejected with a `JSON_TO_TOON_ERROR` error.
