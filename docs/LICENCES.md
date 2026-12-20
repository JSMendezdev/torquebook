# Licence audit of the libraries (2026-12-19)

**Question:** does any library TorqueBook uses stop you from selling it, or force you to
publish your own source code?

**Answer:** no. Nothing found blocks selling TorqueBook as closed-source software. There are
duties (mostly "include the licence text"), listed in section 3.

I am not a lawyer. This is a reading of the licences the libraries declare about themselves.
Before the first real sale, have a lawyer confirm it; this page is what you hand them.

## 1. How it was checked

- `./mvnw org.codehaus.mojo:license-maven-plugin:2.4.0:add-third-party` lists every library,
  including the ones pulled in indirectly, with the licence each declares: **152 libraries**.
- `./mvnw dependency:list -DincludeScope=runtime` lists the ones that end up inside the
  program you would give a customer: **97 libraries**. The other 55 are used only to run
  tests (JUnit, Mockito, Testcontainers and so on) and are never shipped, so their licences
  put no duty on a sale.
- The project's own files were searched for anything bundled from outside: there are no
  fonts, images, icon sets or JavaScript files. The one stylesheet is our own.

Neither command changed `pom.xml` or any project file.

## 2. The 97 shipped libraries, by licence

| Licence | Count | Which | Kind |
|---|---|---|---|
| Apache 2.0 | 78 | Spring, Spring Security, Hibernate, Tomcat, Thymeleaf, Flyway, Jackson, HikariCP and others | permissive |
| Eclipse Distribution License 1.0 (a BSD 3-clause licence) | 7 | JAXB, Jakarta Activation, Angus Activation, istack | permissive |
| MIT | 3 | SLF4J (2), Checker Qual | permissive |
| BSD | 2 | PostgreSQL driver (2-clause), ANTLR runtime (3-clause) | permissive |
| EPL 2.0 **or** LGPL 2.1 (your choice) | 2 | Logback (the logging library) | weak copyleft |
| EPL 2.0 **or** GPL 2 with Classpath Exception (your choice) | 2 | Jakarta Annotations, Jakarta Transaction | weak copyleft |
| EPL 2.0 **or** EDL 1.0 (your choice) | 1 | Jakarta Persistence API | choose EDL: permissive |
| EPL 1.0 **or** MPL 2.0 (your choice) | 1 | H2 database | weak copyleft |
| EPL 2.0 | 1 | AspectJ Weaver | weak copyleft |

Two words used above:

- **Permissive:** use it in a closed-source product; keep the copyright notice and the
  licence text with what you ship.
- **Weak copyleft (EPL, MPL, LGPL):** the sharing duty covers the *library itself*. If you
  changed the library's own code you would have to publish those changes. Code that merely
  *uses* the library, which is all TorqueBook does, stays yours. In C++ terms: linking against
  the library does not make your program part of it.

**Not present anywhere in the shipped set:** plain GPL, AGPL, or any "non-commercial only"
licence. Those are the ones that would have been a problem. Where GPL appears it is one of
two choices and carries the Classpath Exception; in both cases we take the EPL choice.

## 3. What you have to do

Only when you **hand the program to someone** (a jar, an installer, a Docker image):

1. Ship a third-party notices file: each library's name, its licence, and the licence text.
   The first command in section 1 generates the list.
2. Keep the `NOTICE` text of the Apache libraries that have one (Spring, Tomcat and others
   carry it inside their jars; shipping the jars unmodified keeps it).
3. For the six weak-copyleft libraries, say where their source can be got (their public
   project pages). We ship them unmodified, so nothing else is owed.
4. Never edit the source of a weak-copyleft library and ship the result without publishing
   that edit. We have no reason to.

If you instead **host TorqueBook yourself** and customers only use it through a browser, you
are not handing the program over, so items 1 to 3 are not triggered by these licences. Doing
item 1 anyway costs nothing and is good practice.

## 4. Things that are yours to decide

- **TorqueBook has no licence file of its own.** With none, the default is "all rights
  reserved", which suits a product you sell. But if the GitHub repository is public, anyone
  can read the code. Whether it should be private is your call; I do not change it.
- **H2** is the prototype database. A real deployment uses PostgreSQL, whose driver is
  BSD-licensed. Either is fine to ship.
- **Names:** licences do not cover trademarks. Do not use "Spring", "PostgreSQL" and the
  like as part of the product's own name or logo. Saying "built with" is fine.
- **Java itself:** the README names Temurin (free to use and ship, GPL 2 with Classpath
  Exception). Other Java distributions have other terms; if a customer's server uses a
  different one, that is their licence to check, not a TorqueBook dependency.

## 5. When to repeat this

Run the two commands in section 1 again whenever a dependency is added or Spring Boot is
upgraded, and before any release. Look for a licence that is not in the table in section 2.
