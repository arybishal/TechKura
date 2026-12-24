# TechKura v1.4.5

- UAE price fetch fixed: latest Android flagships (OnePlus 15, Xiaomi 17, Vivo X300 Pro, Oppo Find X9 Pro, iQOO 15, Honor Magic8 Pro, Realme GT8 Pro) added to Phones so their noon / Amazon.ae prices fetch too
- Matching rebuilt for real store titles: "12GB RAM 256GB" no longer misread as 12GB storage (this rejected the actual phone), Fold7 = Fold 7, Pro+ = Pro Plus, wrong-variant and accessory listings still rejected
- Multiple search variants per phone (brand+model, model, model+storage), noon catalog API pinned to UAE/AED, search-page and WebView fallbacks with scroll and longer wait
- Prices fetch for ALL phones in the list, not just the top 24; unavailable phones retry after 30 minutes instead of never
- Phone detail now shows a Price check line per store — found AED x / no match / blocked / timeout with check time — so a screenshot shows exactly why a price is missing
- Exact noon.com + Amazon.ae prices only, never estimated — unchanged
- Listen voices, full articles, copyable text, offline 300 tech + 300 AI — all kept
- In-app updates via GitHub Releases (same-key install over the old app)
