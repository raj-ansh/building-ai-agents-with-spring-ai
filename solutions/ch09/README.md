# Chapter 9 — suggested solutions

## Exercise 1: Add a policy

1. Copy `opspilot-knowledge/policy-sources/warranty.html` to
   `privacy.html` and write a short privacy policy: what Kartly stores, how
   long, and how to ask for deletion. Keep the fictional-company line.
2. Render the PDFs again (`policy-sources/render-pdfs.js`; the comment at the
   top says how).
3. Add the file to `Policy.ALL`:

```java
new Policy("privacy.pdf", CUSTOMER)
```

4. Add two questions to `GoldenQuestions.ALL`, each with a phrase that
   appears in the new PDF, for example:

```java
q("How long do you keep my order history?",
        "privacy.pdf", "8 years"),
```

5. Run `RetrievalExperiment` and compare two numbers for chunk size 300: the
   lowest score of a right answer, and the highest score of an off-topic
   question.

What to look for: a new document adds new neighbours for every question,
including the off-topic ones. A privacy policy talks about "your data" and
"your account", so a vague off-topic question can score higher than before.
If the two ranges now touch, 0.5 is no longer a safe threshold. Move it, or
add more off-topic questions until you trust the gap. Do not tune the
threshold on the same three off-topic questions forever.

## Exercise 2: Try the paragraph reader

With the PDFs in the repository, the reader fails at once:

```text
IllegalArgumentException: Document outline (e.g. TOC) is null. Make sure the
PDF document has a table of contents (TOC). If not, consider the
PagePdfDocumentReader...
```

`ParagraphPdfDocumentReader` splits a PDF by its outline, the bookmarks a
PDF viewer shows in its side panel. Chrome adds them when you print with
`page.pdf({ ..., tagged: true, outline: true })`.

With bookmarks, the reader runs and returns one document per section. But
when we printed the result, the titles and the text did not match. For the
returns policy, the document titled "2. Items you cannot return" held the
text of section 1, and the one titled "4. How to start a return" held
section 7. Two sections, one in the warranty and one in the handbook, were
missing. `withReversedParagraphPosition(true)` gave the same result. We did
not trace the cause; the reader relies on the positions stored in the
bookmarks, and these PDFs did not give it what it expects.

So: would you index them? No. Every chunk would carry a wrong title, and
some text would be lost. The lesson is general: print what a document
reader returns, and read it, before you trust a retrieval experiment built
on top of it.

## Exercise 3: Show the scores

```java
@GetMapping("/staff/policies/search")
List<Map<String, Object>> search(@RequestParam String q) {
    return vectorStore.similaritySearch(SearchRequest.builder()
                    .query(q).topK(4).build())
            .stream()
            .map(d -> Map.<String, Object>of(
                    "source", d.getMetadata().get("source"),
                    "page", d.getMetadata().get("page_number"),
                    "score", d.getScore()))
            .toList();
}
```

The search has no threshold on purpose: when you debug a wrong answer, you
want to see the near misses too.

Expose it to staff only, behind the security of Chapter 19. It returns the
staff handbook as readily as any other policy, and it lets the caller probe
the index: someone who can try many questions and read the scores can work
out what the documents say. A customer-facing version would need the
customer filter and should return no scores at all.
