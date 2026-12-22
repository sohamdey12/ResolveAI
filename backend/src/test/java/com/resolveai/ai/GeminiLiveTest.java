package com.resolveai.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.support.ToolCallbacks;

// Opt in explicitly. No production records are read or sent.
@EnabledIfEnvironmentVariable(named = "RESOLVE_LIVE", matches = "true")
class GeminiLiveTest {
  Gemini model = new Gemini(true, System.getenv("GEMINI_API_KEY"));

  @AfterEach
  void close() {
    model.close();
  }

  @Test
  void classification() {
    var suggestion =
        new TicketAdvice(model, null, null)
            .classify(
                "Office Wi-Fi outage",
                "Everyone at fictional Northstar Labs lost all wireless network access this"
                    + " morning.");
    assertEquals("NETWORK", suggestion.category().name());
    assertEquals(TicketAdvice.Team.NETWORK, suggestion.team());
    assertFalse(suggestion.summary().isBlank());
    System.out.println(
        "Live classification: "
            + suggestion.category()
            + " / "
            + suggestion.priority()
            + " / "
            + suggestion.team());
  }

  @Test
  void hardwareRouting() {
    var result =
        new TicketAdvice(model, null, null)
            .classify(
                "Broken laptop screen",
                "One Northstar Labs laptop has a cracked LCD panel. The external monitor works.");
    assertEquals("HARDWARE", result.category().name());
    assertEquals(TicketAdvice.Team.WORKPLACE, result.team());
    assertNotEquals("CRITICAL", result.priority().name());
  }

  @Test
  void embedding() {
    var vector =
        model.embed("title: VPN | text: Choose the corporate gateway at fictional Northstar Labs.");
    assertEquals(768, vector.length);
  }

  @Test
  void ticketFunction() {
    var call =
        model.select(
            "What is the SLA deadline for ticket #27?",
            ToolCallbacks.from(new TicketLookups.Reads(null, null)));
    assertEquals("ticketSla", call.name());
    assertEquals(27, SafeText.JSON.readTree(call.arguments()).get("ticketId").asLong());
  }
}
