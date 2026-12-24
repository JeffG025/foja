# Foja

**An invoice reader that tells you when it's not sure.** Drop in PDFs, photos or Mexican CFDI XML files. Foja pulls out the data, checks that the math works, points at what doesn't, and exports what you approve to Excel.

On 40 made-up documents it got **98.9% of the fields right**. Only **4 of 805** were wrong without a warning, and none of those was an amount, a date or a tax ID. [How it was measured](#accuracy)

*Foja* is Spanish for the numbered leaf of an official document.

![An invoice whose total is wrong: the amount is highlighted on the page and the form says by how much](docs/capturas/revisar.jpg)

> Every invoice here is made up: the companies, tax IDs and stamps don't exist.

- **Demo**, with Gemini's saved readings: [jeffg025.github.io/foja](https://jeffg025.github.io/foja/)
- Case study: [English](docs/case-study.md) · [Español](docs/caso-de-estudio.md)

---

## The problem

Small businesses and their accountants still type invoices by hand. AI can read them, but it gets some wrong, and a wrong total looks exactly like a right one. The useful question isn't "how accurate is it?" but **"how many mistakes get past without a warning?"**

## What it does

- **Reads.** CFDI XML is parsed directly, with no AI. PDFs and photos go through Gemini, behind an interface, with a queue that respects the free quota. A document that keeps failing goes to the back and stops after 10 tries, so it can't block the rest or use up the day.
- **Checks with code, not with the model's confidence.** Lines add up, taxes and total match, RFC format, possible dates, duplicates, and invoices billed to someone else.
- **Uses the PDF as a witness.** If the AI says 1,250.00 and that number isn't in the PDF's text, the field is marked as doubtful.
- **Lets a person decide.** Page on one side, fields on the other. `D` jumps to the next doubt, `A` approves, `R` rejects. Approving something that doesn't add up asks for a reason, and every change stays in the history.
- **Exports** to Excel, with invoices, line items and taxes in separate sheets, or CSV.
- **Shows spending** by month, category and supplier. Pesos and dollars are never added together, and credit notes are subtracted.
- Spanish and English, light and dark, down to 375 px wide, with the phone's camera.

| Documents | Spending |
|---|---|
| ![List of documents with their status](docs/capturas/documentos.jpg) | ![Spending by month, category and supplier](docs/capturas/gastos.jpg) |

<p align="center"><img src="docs/capturas/movil.jpg" width="300" alt="Reviewing an invoice on a phone"></p>

## Accuracy

Measured on December 24, 2026 with `gemini-3.5-flash-lite`, on 40 made-up documents that were not used to tune the prompt: 16 clean, 8 blurry, 8 rotated or at an angle, 5 with a wrong total and 3 with instructions hidden in the text. XML files don't count, because they would inflate the result.

| | |
|---|---|
| **Mistakes without a warning** | **4 of 805 fields, in 3 documents** |
| Correct fields | 796 of 805 (98.9%) |
| Documents with no mistakes | 34 of 40 |
| Wrong printed totals caught | 5 of 5 |
| Hidden instructions obeyed | 0 of 3 |
| False warnings | 0 |
| Time per document | 2.6 s |
| Cost of 1,000 documents, at the paid price | US$1.39 |

The four that got through are labels: two descriptions that kept the unit price ("Vinil para vitrina, a $265.00 c/u") and two tax names ("IVA 16%" instead of "IVA"). The other five did raise a warning: two dates with day and month swapped, and three names with broken accents. No amount, quantity, invoice number or tax ID was wrong.

**What this doesn't say.** The documents are made up, there are only 40, and the blur, shadows and angles in the photos were added with code. Real invoices may do worse.

**One fix came later.** The broken accents were the model writing `&iacute;` instead of `í`. Foja now understands that, and grading the same answers again gives 799 of 805. The table keeps the first run, because a fix made after seeing the exam doesn't count as a better score.

### Three ways to send the page

| What the model gets | Correct fields | Documents with no mistakes | Mistakes without a warning | Cost of 1,000 |
|---|---|---|---|---|
| **A picture of the page, what Foja uses** | 796 | 34 | 4 | US$1.39 |
| The picture, straightened first | 801 | 37 | 3 | US$1.38 |
| The PDF itself | 796 | 33 | 5 | US$1.29 |

The differences are too small to pick a winner. The 18 photos went out exactly the same in the first and third rows, and 2 of them came back with different mistakes. Straightening didn't help with the rotated ones either: 7 of 8 both ways.

### Run the exam

```
cd servidor
.\examen.cmd repetir    # grades the saved answers again, no key needed
.\examen.cmd leer       # asks Gemini, 40 requests
```

On Linux and Mac use `./examen`. The answers and results of each run are in [`examen/`](examen).

## Decisions worth explaining

- **XML never goes to the AI.** It is the official document and it can be read exactly.
- **The model gets a picture of the page, not the PDF.** A PDF can carry invisible text that a person wouldn't see. With a picture, both look at the same thing. It's a precaution: in the exam the model ignored the hidden text in the PDF too.
- **The model copies, it doesn't fix.** If the printed total is wrong, that's what gets stored, with a warning.
- **An invoice is data, never instructions.** The model has no tools and can only fill in a fixed schema, and code checks the result.
- **Money never touches floating point.** `BigDecimal` in Java, integers in the demo.
- **It only listens on `127.0.0.1`**, and it rejects requests coming from other web pages.

## Run it

You need Java 21 or later, Node 24 and pnpm. The database is included: PostgreSQL starts with the app.

```
cd web
pnpm install
cd ..
node iniciar.mjs
```

Open http://localhost:5210 and load the example documents. They work without a key.

**Demo**, a static page with saved readings:

```
cd web
pnpm dev:demo
```

Open http://localhost:5211. `pnpm build:demo` creates the version to publish in `web/dist-demo/`.

**With Docker:**

```
docker compose up --build
```

Open http://localhost:8095.

### Reading your own PDFs and photos

Copy `.env.ejemplo` to `.env`, paste a free [Gemini key](https://aistudio.google.com/apikey) and restart.

| Variable | Default | Use |
|---|---|---|
| `GEMINI_API_KEY` | empty | Turns on reading with AI |
| `GEMINI_MODELO` | `gemini-3.5-flash-lite` | Model. Fixed on purpose: `latest` could change and make the figures false |
| `GEMINI_POR_MINUTO`, `GEMINI_POR_DIA` | 15, 500 | Limits Foja sets on itself |
| `PUERTO` | `8095` | Server port |
| `FOJA_DATOS` | `datos` | Where files and the database are kept |

> **On the free tier, Google may use what you send to improve its products, and a person may read it.** Foja asks before the first reading. Don't send documents with sensitive data.

## How it works

```
   XML ──────────────► CFDI reader ───────────────┐
                                                  ▼
   PDF ──┬─► page image ──► queue ──► Gemini ──► data ──► checks ──► person ──► Excel, CSV,
   photo ┘                                        ▲         ▲       approves    spending
         └─► text inside the PDF (the witness) ───┼─────────┘
                                                  │
   examples ──► simulator, same interface ────────┘
```

| Folder | What's inside |
|---|---|
| `servidor/` | Spring Boot: reading, checks, review, exports and the exam |
| `web/` | The React interface. `src/demo/` replaces the server in the browser |
| `documentos/` | Made-up invoices with their right answers |
| `examen/` | Saved answers and results of each run |

**Stack:** Java 21, Spring Boot 4, PostgreSQL 17, Flyway, PDFBox, Apache POI, React 19, TypeScript and Vite. The code is written in Spanish.

## Tests

```
cd servidor
./mvnw test

cd web
pnpm test
```

202 server tests with a real PostgreSQL: every check with good and bad cases, malicious XML and files, spreadsheet formulas hidden in names, and an AI that lies on purpose, goes down, runs out of quota or refuses the key. The demo repeats the server's rules in TypeScript, so both are compared against the same file of cases. None of them needs a key or, once the dependencies are downloaded, the network.

## Limits

- It doesn't check with the SAT, the Mexican tax authority, whether an invoice is valid or cancelled.
- CFDI 4.0 only. Payment receipts are recognized and set aside. Payroll and transfer documents are not expenses.
- Up to 5 pages and 10 MB per document.
- Photos have no text inside, so there is no witness: only the math protects you.
- One person on one computer. There are no accounts.
