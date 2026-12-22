package com.resolveai.knowledge;

import static com.resolveai.common.Api.*;

import com.resolveai.accounts.Account;
import com.resolveai.audit.Audit;
import com.resolveai.tickets.Ticket.Category;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

enum State {
  DRAFT,
  PUBLISHED,
  ARCHIVED
}

@Entity
@Table(name = "articles")
class Article {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String title, body;

  @Enumerated(EnumType.STRING)
  Category category;

  @Enumerated(EnumType.STRING)
  State state;

  @ManyToOne Account author;
  Instant updatedAt;
  @Version long version;
}

interface Articles extends JpaRepository<Article, Long> {
  @Query(
      "select a from Article a join fetch a.author where :staff=true or a.state=PUBLISHED order by"
          + " a.updatedAt desc")
  List<Article> visible(boolean staff);
}

@RestController
@Transactional
@RequestMapping("/api/articles")
class Knowledge {
  private final Articles articles;
  private final Audit audit;

  Knowledge(Articles articles, Audit audit) {
    this.articles = articles;
    this.audit = audit;
  }

  record Input(
      @NotBlank @Size(max = 160) String title,
      @NotBlank @Size(max = 30000) String body,
      @NotNull Category category,
      @NotNull State state,
      Long version) {}

  record View(
      long id,
      String title,
      String body,
      Category category,
      State state,
      String author,
      Instant updatedAt,
      long version) {
    View(Article a) {
      this(a.id, a.title, a.body, a.category, a.state, a.author.name, a.updatedAt, a.version);
    }
  }

  @GetMapping
  List<View> list(@RequestAttribute Account actor) {
    return articles.visible(actor.staff()).stream().map(View::new).toList();
  }

  @PostMapping
  View create(@RequestAttribute Account actor, @Valid @RequestBody Input data) {
    actor.requireStaff();
    var a = new Article();
    a.author = actor;
    return save(actor, data, a);
  }

  @PutMapping("/{id}")
  View edit(
      @RequestAttribute Account actor, @PathVariable long id, @Valid @RequestBody Input data) {
    actor.requireStaff();
    var a = articles.findById(id).orElseThrow(() -> missing());
    if (data.version == null) throw bad("Missing article version.");
    check(a.version, data.version);
    return save(actor, data, a);
  }

  private View save(Account actor, Input input, Article a) {
    a.title = input.title.strip();
    a.body = input.body.strip();
    a.category = input.category;
    a.state = input.state;
    a.updatedAt = Instant.now();
    articles.saveAndFlush(a);
    audit.record(actor, "Saved " + a.state, "Article #" + a.id);
    return new View(a);
  }
}
