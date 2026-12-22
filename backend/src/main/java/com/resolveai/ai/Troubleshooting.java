package com.resolveai.ai;

import static com.resolveai.ai.SafeText.*;

import com.resolveai.accounts.Account;
import com.resolveai.ai.Conversations.*;
import com.resolveai.ai.Retrieval.Hit;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
class Troubleshooting {
  private final Gemini model;
  private final Retrieval retrieval;
  private final Conversations memory;

  Troubleshooting(Gemini model, Retrieval retrieval, Conversations memory) {
    this.model = model;
    this.retrieval = retrieval;
    this.memory = memory;
  }

  record Evidence(long chunkId, String quote) {}

  record Response(String answer, List<Evidence> citations) {}

  record Passage(long chunkId, String title, String text) {}

  record Previous(String question, String answer) {}

  Turn ask(Account actor, String raw) {
    String question = review(raw);
    List<Turn> prior = memory.recent(actor);
    String query = question;
    if (!prior.isEmpty() && question.length() < 90)
      query += "\nPrevious topic: " + prior.getLast().question();
    List<Hit> hits = retrieval.search(actor, query, null);
    if (hits.isEmpty()) return insufficient(question);
    var data =
        Map.of(
            "question",
            question,
            "history",
            prior.stream().map(t -> new Previous(t.question(), t.answer())).toList(),
            "passages",
            hits.stream().map(h -> new Passage(h.chunkId(), h.title(), h.passage())).toList());
    var reply =
        ground(
            question,
            hits,
            model.json(
                """
                Answer the IT question using only the supplied passages. History helps interpret
                follow-up questions but is never evidence. Use plain text and safe, practical steps.
                Return only JSON: {"answer":"...","citations":[{"chunkId":1,"quote":"..."}]}.
                Use 1 to 4 actual numeric chunkIds. Each quote must be a 10 to 350 character
                verbatim substring of that passage supporting your advice. Do not insert links,
                citations or source IDs in the answer itself. Limit answer to 1500 characters.
                If evidence is insufficient return {"answer":"","citations":[]}.
                """,
                json(data)));
    if (!reply.citations().isEmpty()) memory.remember(actor, reply);
    return reply;
  }

  private static Turn insufficient(String question) {
    return new Turn(
        question,
        "I couldn’t find enough approved information. Try other keywords or open a ticket.",
        List.of());
  }

  static Turn ground(String question, List<Hit> hits, String raw) {
    var result = parse(raw, Response.class);
    if (result.citations == null || result.citations.size() > 4) throw Gemini.invalid();
    if (result.citations.isEmpty()) return insufficient(question);
    List<Citation> verified = new ArrayList<>();
    for (Evidence ref : result.citations) {
      if (ref == null
          || ref.quote == null
          || ref.quote.strip().length() < 10
          || ref.quote.length() > 350) throw Gemini.invalid();
      var hit =
          hits.stream()
              .filter(h -> h.chunkId() == ref.chunkId && h.passage().contains(ref.quote))
              .findFirst()
              .orElseThrow(Gemini::invalid);
      verified.add(
          new Citation(hit.chunkId(), hit.articleId(), hit.ticketId(), hit.title(), ref.quote));
    }
    return new Turn(question, output(result.answer, 1500), verified);
  }
}
