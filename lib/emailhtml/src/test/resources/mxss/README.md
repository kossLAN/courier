# Email sanitizer mXSS corpus

These synthetic, non-executing fixtures cover browser parser mutation and URI
normalization cases at the final email-rendering boundary.

The namespace-confusion shapes are reduced from the public DOMPurify regression
suite and SonarSource's mXSS cheat sheet:

- <https://github.com/cure53/DOMPurify>
- <https://sonarsource.github.io/mxss-cheatsheet/examples/>

The URI cases cover Android WebView-relevant scheme obfuscation, unquoted
attributes, active SVG data documents, and `srcset` candidate bypasses. Keep the
payloads on one line because `corpus.tsv` is parsed as `name<TAB>html`.
