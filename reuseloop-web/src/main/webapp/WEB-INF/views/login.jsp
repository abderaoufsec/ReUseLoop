<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Sign in - ReUseLoop</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body class="auth-shell">
<main class="auth-card">
    <a class="brand" href="${pageContext.request.contextPath}/home">ReUseLoop</a>
    <h1>Sign in</h1>
    <p class="meta">Continue to your campus resource exchange.</p>

    <c:if test="${registered}">
        <p role="status">Your account was created. You can sign in now.</p>
    </c:if>
    <c:if test="${loggedOut}">
        <p role="status">You have been signed out.</p>
    </c:if>
    <c:if test="${not empty error}">
        <p role="alert"><c:out value="${error}"/></p>
    </c:if>

    <form method="post" action="${pageContext.request.contextPath}/login">
        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
        <input type="hidden" name="next" value="<c:out value='${next}'/>">

        <p>
            <label for="email">E-mail address</label><br>
            <input type="email" id="email" name="email" required
                   maxlength="254" autocomplete="username"
                   value="<c:out value='${email}'/>">
        </p>
        <p>
            <label for="password">Password</label><br>
            <input type="password" id="password" name="password" required
                   maxlength="128" autocomplete="current-password">
        </p>

        <button type="submit">Sign in</button>
    </form>

    <p>No account yet? <a href="${pageContext.request.contextPath}/register">Create an account</a></p>
</main>
</body>
</html>
