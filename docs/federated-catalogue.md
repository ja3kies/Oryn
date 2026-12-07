# Oryn catalogue search and import

From Discover, choose **Find a book**. Submit a title or author explicitly,
then choose a language if useful. Oryn sends the query to the supported
catalogues, groups conservatively matching titles and authors, and retains each
edition's source, known language and available action. A provider failure is
reported without discarding results from the others.

Only show **Download and add** when a supported file is verified by an
allowlisted public acquisition link. The existing importer stages the download,
verifies the detected format, and registers the book in the library. Downloads
use no browser credentials; every redirect has to stay on the allowlist. The
edition identity is durable between app launches so rediscovering the same
Gutenberg edition does not add a duplicate. Different editions are not merged
at import time. A saved result offers **Read**.

| Catalogue | Native search | Native import | Reason or constraint |
| --- | --- | --- | --- |
| [Project Gutenberg](https://www.gutenberg.org/) | Yes | Public EPUB | First-party OPDS acquisition links; verified a real EPUB from the Verne entry. |
| [Wikisource (French)](https://fr.wikisource.org/) | Yes, for French works | Public EPUB | Whole works with an explicit same-book Wikimedia export link. Verified Verne’s actual EPUB 3 package. |
| [Standard Ebooks](https://standardebooks.org/ebooks) | Yes | Site only | Public detail pages; the regular download link serves a browser interstitial, not a direct EPUB. The OPDS feed currently requires access; Oryn does not bypass it. |
| [Internet Archive](https://archivesupport.zendesk.com/hc/en-us/articles/360018359991-Search-A-Basic-Guide) | Yes | Public EPUB with a public-domain statement | Bibliographic detail remains available without an eligible file. Native import needs matching item metadata, CC0/Public Domain Mark, no access/file restrictions, and a conventional public EPUB. No lending, Adobe or LCP handling. |
| [Gallica](https://api.bnf.fr/fr/api-opds-du-catalogue-de-livres-numeriques-de-gallica), [DOAB](https://doabooks.org/en/librarians/doab-metadata) | Site only for now | No native import yet | The official endpoints were documented but denied the test environment. No scraping around that restriction. |
| [BDeBooks (French catalogue)](https://bdebooks.com/fr/french/) | Site search | Direct user-tapped same-origin EPUB/PDF links only; native confirmation otherwise | No documented public search feed found. The Classics card uses the existing embedded browser; no bulk fetching, URL rewriting, or download-token extraction. See the [provider terms](https://bdebooks.com/terms). |
| Other entries in the directory | Site only for now | Existing manual import when supported | Treat each source independently. Do not claim a match or show an automatic download without a verified integration and file. |

On recognized Gutenberg and French Wikisource book pages, the embedded browser offers a persistent
bottom action only when the page contains a same-book EPUB acquisition link.
The site content remains scrollable above it. Other sites continue using the
regular explicit download interaction, with its normal safety checks.

These search results are bounded candidates, not an exhaustive index and not a
claim that every language translation has been matched. Extending coverage means
validating one source at a time: an actual search result, a documented access
mode, and a real compatible file before enabling a direct import.

## Progressive search

- Results arrive as each catalogue responds. Already displayed works and their
  original actions stay in place, even when a verified EPUB is added later.
- The status row shows finished attempts and failures. Its details distinguish waiting,
  empty replies, editions found, and unavailable sources; retrying a failed source
  does not restart the others or discard their results.
- The query is sent on submission, not while typing. Submitting a new search,
  changing the language, or leaving the screen cancels outstanding requests.
- No decorative motion or sound is used when results arrive. The row provides
  a polite TalkBack status and explicit retry controls. References:
  [Compose semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics),
  [stable list keys](https://developer.android.com/develop/ui/compose/lists#item-keys).

## Internet Archive checks

Oryn uses the documented item search API and [item metadata API](https://doc-tools.readthedocs.io/en/ia-test-gsod/md-read.html). It returns up to 12 items, with no more than three parallel metadata requests for search hits marked public domain. Search sends only the title/author and optional language, never a library history or account. An item without a compatible, explicitly public-domain file opens its Archive.org detail page.

A public-domain label is supplied by the item uploader and is not an independent rights determination. The Android importer still verifies that the file is a supported EPUB; it follows only the archive's HTTPS file route or a matching storage redirect for **the same item and filename**, without cookies. It does not process loans, private files, encrypted EPUBs, accounts, or access workarounds. Internet Archive item metadata and formats can change.

Live check on 2026-12-05: searched Archive.org, loaded item metadata, and retrieved the CC0-labeled `jane-austen_pride-and-prejudice` EPUB through the official download route and its matching storage redirect. The response was HTTP 200 and the EPUB ZIP declared `application/epub+zip`. This check does not cover every edition or on-device reading.
