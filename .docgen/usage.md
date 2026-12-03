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

A JSON document nested deeper than `maxNestingDepth` levels (256 by default, which is also the maximum) is rejected with a `JSON_TO_TOON_ERROR` error. Every object and every array counts as one level, as they do on the TOON side.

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

A TOON document nested deeper than `maxNestingDepth` levels (256 by default, which is also the maximum) is rejected with a `JSON_TO_TOON_ERROR` error. The limit applies both to the indentation of the document and to the nesting of the decoded value, so the dotted keys that `expandPaths` turns into nested objects count too. Every object and every array counts as one level.
