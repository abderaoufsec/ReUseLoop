<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Publish a Resource</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>

<main>
    <h1>Publish a Resource</h1>

    <c:if test="${not empty error}">
        <p class="toast error"><c:out value="${error}"/></p>
    </c:if>

    <div id="bookLookupPanel" hidden>
        <h2>Book metadata lookup</h2>
        <p>For book listings, enter an ISBN to retrieve available metadata from Open Library.</p>
        <p>
            <label for="bookIsbn">ISBN-10 or ISBN-13</label><br>
            <input type="text" id="bookIsbn" maxlength="20"
                   autocomplete="off" inputmode="text"
                   placeholder="e.g. 9780140328721">
            <button type="button" id="lookupBookButton">Look up book</button>
            <button type="button" id="useBookMetadataButton" hidden>Use metadata in form</button>
        </p>
        <p id="bookLookupStatus" role="status" aria-live="polite"></p>
        <div id="bookLookupDetails" hidden>
            <img id="bookCover" alt="Book cover supplied by Open Library"
                 width="100" loading="lazy" hidden>
            <p id="bookAuthors"></p>
            <p id="bookYear"></p>
            <p><a id="bookSource" target="_blank" rel="noopener noreferrer" hidden>
                View book record on Open Library
            </a></p>
        </div>
    </div>

    <form method="post" action="${contextPath}/resources/publish" enctype="multipart/form-data">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>

        <p>
            <label for="title">Title <span class="required">*</span></label><br>
            <input type="text" id="title" name="title" required maxlength="160"
                   value="<c:out value='${title}'/>">
            <c:if test="${not empty errors.title}">
                <br><small role="alert"><c:out value="${errors.title}"/></small>
            </c:if>
        </p>

        <p>
            <label for="description">Description <span class="required">*</span></label><br>
            <textarea id="description" name="description" required
                      maxlength="4000"><c:out value='${description}'/></textarea>
            <c:if test="${not empty errors.description}">
                <br><small role="alert"><c:out value="${errors.description}"/></small>
            </c:if>
        </p>

        <p>
            <label for="categoryId">Category <span class="required">*</span></label><br>
            <select id="categoryId" name="categoryId" required>
                <option value="">Select a category</option>
                <c:forEach items="${categories}" var="cat">
                    <option value="${cat.id}" data-slug="${cat.slug}" <c:if test="${cat.id == categoryId}">selected</c:if>><c:out value="${cat.name}"/></option>
                </c:forEach>
            </select>
            <c:if test="${not empty errors.categoryId}">
                <br><small role="alert"><c:out value="${errors.categoryId}"/></small>
            </c:if>
        </p>

        <p>
            <label for="condition">Condition <span class="required">*</span></label><br>
            <select id="condition" name="condition" required>
                <option value="">Select a condition</option>
                <c:forEach items="${conditions}" var="cond">
                    <option value="${cond}" <c:if test="${cond == condition}">selected</c:if>><c:out value="${cond}"/></option>
                </c:forEach>
            </select>
            <c:if test="${not empty errors.itemCondition}">
                <br><small role="alert"><c:out value="${errors.itemCondition}"/></small>
            </c:if>
        </p>

        <p>
            <label for="location">Location (e.g. building/room)</label><br>
            <input type="text" id="location" name="location" maxlength="160"
                   value="<c:out value='${location}'/>">
            <c:if test="${not empty errors.location}">
                <br><small role="alert"><c:out value="${errors.location}"/></small>
            </c:if>
        </p>

        <p>
            <label for="quantity">Quantity <span class="required">*</span></label><br>
            <input type="number" id="quantity" name="quantity" required min="1" max="10000"
                   value="<c:out value='${quantity}'/>">
            <c:if test="${not empty errors.quantity}">
                <br><small role="alert"><c:out value="${errors.quantity}"/></small>
            </c:if>
        </p>

        <p>
            <label for="image">Image (optional, JPG/PNG/WEBP, max 5 MB)</label><br>
            <input type="file" id="image" name="image" accept="image/jpeg,image/png,image/webp">
            <c:if test="${not empty errors.imageUrl}">
                <br><small role="alert"><c:out value="${errors.imageUrl}"/></small>
            </c:if>
        </p>

        <button type="submit" class="btn">Publish resource</button>
    </form>

    <script>
    (() => {
        const contextPath = "${pageContext.request.contextPath}";
        const categorySelect = document.getElementById("categoryId");
        const panel = document.getElementById("bookLookupPanel");
        const isbnInput = document.getElementById("bookIsbn");
        const lookupButton = document.getElementById("lookupBookButton");
        const useButton = document.getElementById("useBookMetadataButton");
        const status = document.getElementById("bookLookupStatus");
        const details = document.getElementById("bookLookupDetails");
        const titleInput = document.getElementById("title");
        const descriptionInput = document.getElementById("description");
        const authorsText = document.getElementById("bookAuthors");
        const yearText = document.getElementById("bookYear");
        const cover = document.getElementById("bookCover");
        const source = document.getElementById("bookSource");
        let selectedBook = null;

        function updateBookLookupVisibility() {
            const selected = categorySelect.selectedOptions[0];
            panel.hidden = !selected || selected.dataset.slug !== "books";
        }

        categorySelect.addEventListener("change", updateBookLookupVisibility);
        updateBookLookupVisibility();

        lookupButton.addEventListener("click", async () => {
            const isbn = isbnInput.value.trim();
            if (!isbn) {
                status.textContent = "Enter an ISBN first.";
                return;
            }

            lookupButton.disabled = true;
            useButton.hidden = true;
            details.hidden = true;
            status.textContent = "Looking up book details…";

            try {
                const url = contextPath + "/api/books/lookup?isbn="
                    + encodeURIComponent(isbn);
                const response = await fetch(url, {
                    method: "GET",
                    credentials: "same-origin",
                    headers: { "Accept": "application/json" }
                });
                let payload = {};
                try {
                    payload = await response.json();
                } catch (ignored) {
                    payload = {};
                }
                if (!response.ok) {
                    throw new Error(payload.error?.message
                        || "The book lookup could not be completed.");
                }

                selectedBook = payload.book;
                if (!selectedBook) {
                    throw new Error("No book details were returned.");
                }

                authorsText.textContent = Array.isArray(selectedBook.authors)
                    && selectedBook.authors.length
                    ? "Author(s): " + selectedBook.authors.join(", ")
                    : "Author information is unavailable.";
                yearText.textContent = selectedBook.firstPublishedYear
                    ? "First published: " + selectedBook.firstPublishedYear
                    : "Publication year is unavailable.";

                cover.hidden = !selectedBook.coverUrl;
                if (selectedBook.coverUrl) {
                    cover.src = selectedBook.coverUrl;
                }
                source.hidden = !selectedBook.openLibraryUrl;
                if (selectedBook.openLibraryUrl) {
                    source.href = selectedBook.openLibraryUrl;
                }

                details.hidden = false;
                useButton.hidden = false;
                status.textContent = "Book found. Review the details, then choose whether to use them.";
            } catch (error) {
                selectedBook = null;
                status.textContent = error.message || "Book lookup failed.";
            } finally {
                lookupButton.disabled = false;
            }
        });

        useButton.addEventListener("click", () => {
            if (!selectedBook) {
                return;
            }

            titleInput.value = selectedBook.title || titleInput.value;

            const metadata = [];
            if (Array.isArray(selectedBook.authors)
                    && selectedBook.authors.length) {
                metadata.push("Author(s): " + selectedBook.authors.join(", "));
            }
            if (selectedBook.firstPublishedYear) {
                metadata.push("First published: "
                    + selectedBook.firstPublishedYear);
            }

            if (metadata.length) {
                const marker = "Book metadata (Open Library):";
                const existing = descriptionInput.value
                    .split(/\\n\\s*\\nBook metadata \\(Open Library\\):/)[0]
                    .trim();
                descriptionInput.value = [existing,
                    marker + " " + metadata.join("; ")]
                    .filter(Boolean).join("\\n\\n");
            }

            status.textContent = "The title and available metadata were added. Review and edit the form before publishing.";
        });
    })();
    </script>

    <p><a href="${contextPath}/resources">&larr; Back to browse</a></p>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
