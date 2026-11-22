<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Edit Resource</title>
    <c:import page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<c:import page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>

<main>
    <h1>Edit Resource</h1>

    <c:if test="${not empty error}">
        <p class="toast error"><c:out value="${error}"/></p>
    </c:if>

    <form method="post" action="${contextPath}/resources/edit" enctype="multipart/form-data">
        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}"/>
        <input type="hidden" name="id" value="${resource.id}"/>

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
                <c:forEach items="${categories}" var="category">
                    <option value="${category.id}" <c:if test="${category.id == categoryId}">selected</c:if>><c:out value="${category.name}"/></option>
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
                <c:forEach items="${conditions}" var="condition">
                    <option value="${condition}" <c:if test="${condition == condition}">selected</c:if>><c:out value="${condition}"/></option>
                </c:forEach>
            </select>
            <c:if test="${not empty errors.itemCondition}">
                <br><small role="alert"><c:out value="${errors.itemCondition}"/></small>
            </c:if>
        </p>

        <p>
            <label for="location">Location</label><br>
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
            <label for="image">Replace image (optional, JPG/PNG/WEBP, max 5 MB)</label><br>
            <input type="file" id="image" name="image" accept="image/jpeg,image/png,image/webp">
            <c:if test="${not empty currentImageUrl}">
                <br><img src="${contextPath}/images/<c:out value='${currentImageUrl}'/>" alt="Current image" style="max-width:200px;margin-top:0.5rem;border:1px solid #ddd;border-radius:4px;">
            </c:if>
            <c:if test="${not empty errors.imageUrl}">
                <br><small role="alert"><c:out value="${errors.imageUrl}"/></small>
            </c:if>
        </p>

        <button type="submit" class="btn">Save changes</button>
        <a href="${contextPath}/resources/detail?id=${resource.id}" class="btn secondary">Cancel</a>
    </form>
</main>

<c:import page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
