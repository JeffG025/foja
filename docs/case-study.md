# Case study: an invoice reader that says when it's in doubt

**Foja** · local web app
**Role:** sole developer (product, backend, frontend, reading with AI)
**Stack:** Java · Spring Boot · PostgreSQL · React · TypeScript · Gemini

*Versión en español: [caso-de-estudio.md](caso-de-estudio.md)*

---

## In short

An AI model can read an invoice. It can also misread one, and a wrong total looks the same as a right one. Foja reads invoices from PDFs, photos or XML, checks every value with code, and points a person only at what doesn't add up.

The hard part wasn't connecting the AI. It was deciding **when not to believe it**.

On 40 made-up documents it got 98.9% of the fields right. Of its 9 mistakes, 5 raised a warning and 4 got through, none of them in an amount, a date or a tax ID.

## The problem

- Many small businesses still type in their invoices by hand.
- AI tools advertise their accuracy, but not how many mistakes get through without a warning.
- In Mexico the official invoice is an XML file, and reading it with AI only adds mistakes.

## What I did

### 1. Use AI only where it's needed

A CFDI XML already has every value in its place, so it is read directly and exactly. AI is used only for PDFs and photos, behind an interface. A simulator takes its place in the tests and the examples, so everything works without a key.

### 2. Not ask the model how sure it is

The "confidence" a model reports isn't a measurement. Foja marks a field as doubtful when something that can be checked fails:

- The lines add up to the subtotal, and subtotal, discounts and taxes give the total.
- What the AI said appears in the PDF's own text. That text is a witness, and it costs no requests.
- The tax ID has the right shape, the date is possible, and the invoice isn't a duplicate.

The model is told to copy, not to fix. If the printed total is wrong, it is stored that way, with a warning that says by how much.

### 3. Treat every invoice as something that could lie

A PDF can carry invisible text with instructions for the AI. So the model gets a picture of the page, the same thing the person sees, and can only fill in a fixed schema. A supplier called `=HYPERLINK(...)` reaches Excel as text. The XML can't open other files.

### 4. Design for someone reviewing fifty

The page on one side and the data on the other. Choosing a field highlights it on the page. One key jumps to the next doubt and another approves. Approving something that doesn't add up asks for a reason, and every change stays in the history.

### 5. Use it, and find my own mistakes

The tests passed. These came up when using the app and the real model:

| What happened | Why | Now |
|---|---|---|
| Tests passed but the program wouldn't start | The tests used a full path, the program one starting with `..` | GitHub will also start the program the way a person would |
| After fixing a total, the approve key typed over it | The field stayed active when there were no doubts left | The field is released |
| The highlight on the page failed in every PDF | The server counted pages from 0 and the screen from 1 | Fixed, and checked on a two-page document |
| With several invoices from one supplier, each asked for its category | It was only remembered for later uploads | The ones waiting take it too |
| A sudden shutdown left the database running | Windows doesn't close child programs | It is detected on the next start and shut down properly |
| Gemini rejected the very first request | A limit on the length of lists made the schema too complex for it. My fake server accepted anything | The limit is checked when the answer arrives, and a test guards the schema |
| On receipts, the AI made up unit prices | It divided the amount by the quantity | The instructions say to leave empty what isn't printed |
| One document that always failed would have blocked the rest and used up the day's quota | The queue always went back to the first one. I noticed when Gemini said it was overloaded six times | The failing one goes to the back and stops with an error after 10 tries |

### 6. Measure it without fooling myself

I kept two sets of documents: 12 to adjust the instructions and 40 for the exam, which stayed out of the adjustments. This is what came out:

- **I publish the first run.** It showed a bug: sometimes the model writes `&iacute;` instead of `í`. With the fix, the same answers give 799 fields instead of 796. That is a repair made after seeing the exam, not a better score.
- **Straightening crooked photos didn't pay off,** and neither did sending the PDF instead of a picture. The three ways differ about as much as the model differs from itself: of 18 photos sent twice exactly the same, 2 came back with different mistakes.
- **My precaution against hidden text isn't proven.** The model ignored it in the PDF too. I still send a picture, because it costs almost the same and it's what the person sees.

## Result

- **796 of 805 fields right (98.9%)** and 34 of 40 documents with no mistakes.
- **4 mistakes without a warning,** in 3 documents. All are labels, like "IVA 16%" instead of "IVA".
- It caught the 5 wrong totals, ignored the 3 hidden instructions and gave no false warnings.
- 2.6 seconds per document, and US$1.39 per 1,000 at the paid price.
- 202 server tests against a real database, with no key.
- The demo runs in the browser with the same rules: both versions are compared against the same file of cases.
- The model's answers are saved, so anyone can grade them again without a key.

## What I still don't know

**How it does with real invoices.** The 40 documents are made up, and the blur and shadows in the photos were added with code. With a client, the first step would be to run the same exam on their own invoices.

## What I'd bring to a client project

Measure the mistakes that get through without a warning, not just accuracy. Check with rules whatever can be checked. And leave the last word to the person, with as little work as possible.
