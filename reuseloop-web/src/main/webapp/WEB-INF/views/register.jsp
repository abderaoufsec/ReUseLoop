<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Register - ReUseLoop</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body class="auth-shell"><main class="auth-card">
    <a class="brand" href="${pageContext.request.contextPath}/home">ReUseLoop</a>
    <h1>Create a student account</h1>
    <p>Public registration always creates a student account. Staff and
       administrator roles are assigned by the university.</p>

    <c:if test="${not empty error}">
        <p role="alert"><c:out value="${error}"/></p>
    </c:if>

    <form method="post" action="${pageContext.request.contextPath}/register">
        <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">

        <p>
            <label for="fullName">Full name</label><br>
            <input type="text" id="fullName" name="fullName" required
                   minlength="2" maxlength="120" autocomplete="name"
                   value="<c:out value='${fullName}'/>">
            <c:if test="${not empty errors.fullName}">
                <br><small role="alert"><c:out value="${errors.fullName}"/></small>
            </c:if>
        </p>

        <p>
            <label for="email">E-mail address</label><br>
            <input type="email" id="email" name="email" required
                   maxlength="254" autocomplete="username"
                   value="<c:out value='${email}'/>">
            <c:if test="${not empty errors.email}">
                <br><small role="alert"><c:out value="${errors.email}"/></small>
            </c:if>
        </p>

        <p>
            <label for="password">Password</label><br>
            <input type="password" id="password" name="password" required
                   minlength="10" maxlength="128" autocomplete="new-password">
            <br><small>At least 10 characters, including a letter and a digit.</small>
            <c:if test="${not empty errors.password}">
                <br><small role="alert"><c:out value="${errors.password}"/></small>
            </c:if>
        </p>

        <p>
            <label for="confirmPassword">Confirm password</label><br>
            <input type="password" id="confirmPassword" name="confirmPassword"
                   required minlength="10" maxlength="128"
                   autocomplete="new-password">
            <c:if test="${not empty errors.confirmPassword}">
                <br><small role="alert"><c:out value="${errors.confirmPassword}"/></small>
            </c:if>
        </p>

        <button type="submit">Create account</button>
    </form>

    <p>Already registered? <a href="${pageContext.request.contextPath}/login">Sign in</a></p>
</main>
</body>
</html>
