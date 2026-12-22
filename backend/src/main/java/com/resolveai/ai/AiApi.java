package com.resolveai.ai;

import com.resolveai.accounts.Account;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
class AiApi {
  private final Gemini model;
  private final TicketAdvice advice;
  private final TicketLookups tools;
  private final Retrieval retrieval;
  private final Troubleshooting assistant;
  private final Conversations memory;

  AiApi(
      Gemini model,
      TicketAdvice advice,
      TicketLookups tools,
      Retrieval retrieval,
      Troubleshooting assistant,
      Conversations memory) {
    this.model = model;
    this.advice = advice;
    this.tools = tools;
    this.retrieval = retrieval;
    this.assistant = assistant;
    this.memory = memory;
  }

  record Availability(boolean enabled) {}

  record Question(@NotBlank @Size(max = 1200) String question, boolean demo) {}

  record Incident(
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 8000) String description,
      boolean demo) {}

  record Analyze(@NotNull Long version, boolean demo) {}

  @GetMapping("/status")
  Availability status() {
    return new Availability(model.available());
  }

  @PostMapping("/classify")
  TicketAdvice.Classification classify(@Valid @RequestBody Incident input) {
    SafeText.consent(input.demo);
    return advice.classify(input.title, input.description);
  }

  @PostMapping("/tickets/{id}")
  TicketAdvice.Advice analyze(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Analyze input) {
    SafeText.consent(input.demo);
    return advice.advise(actor, id, input.version);
  }

  @PostMapping("/search")
  List<Retrieval.Hit> search(@RequestAttribute Account actor, @Valid @RequestBody Question input) {
    SafeText.consent(input.demo);
    return retrieval.search(actor, SafeText.review(input.question), null);
  }

  @PostMapping("/ask")
  Conversations.Turn ask(@RequestAttribute Account actor, @Valid @RequestBody Question input) {
    SafeText.consent(input.demo);
    return assistant.ask(actor, input.question);
  }

  @PostMapping("/lookup")
  TicketLookups.Result lookup(@RequestAttribute Account actor, @Valid @RequestBody Question input) {
    SafeText.consent(input.demo);
    return tools.answer(actor, input.question);
  }

  @GetMapping("/history")
  List<Conversations.Turn> history(@RequestAttribute Account actor) {
    return memory.recent(actor);
  }

  @DeleteMapping("/history")
  void clear(@RequestAttribute Account actor) {
    memory.clear(actor);
  }
}
