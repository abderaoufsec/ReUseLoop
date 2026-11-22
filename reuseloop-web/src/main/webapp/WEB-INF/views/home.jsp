<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Campus Exchange</title>
</head>
<body>
    <h1>Welcome to ReUseLoop!</h1>
    <p>Campus Resource Exchange and Reuse Platform</p>

    <c:if test="${not empty sessionScope.authUser}">
        <p>
            Signed in as
            <strong><c:out value="${sessionScope.authUser.fullName}"/></strong>
            (<c:out value="${sessionScope.authUser.role.label}"/>).
        </p>

        <nav>
            <a href="${pageContext.request.contextPath}/home">Home</a>
            <c:if test="${sessionScope.authUser.staffOrAdmin}">
                | <a href="${pageContext.request.contextPath}/staff/dashboard">Staff area</a>
            </c:if>
            <c:if test="${sessionScope.authUser.admin}">
                | <a href="${pageContext.request.contextPath}/admin/dashboard">Admin area</a>
            </c:if>
        </nav>

        <form method="post" action="${pageContext.request.contextPath}/logout">
            <input type="hidden" name="csrfToken"
                   value="<c:out value='${sessionScope.csrfToken}'/>">
            <button type="submit">Sign out</button>
        </form>
    </c:if>

    <h2>Our mission</h2>
    <p>Share resources, reduce waste, and help students.</p>
</body>
</html>
