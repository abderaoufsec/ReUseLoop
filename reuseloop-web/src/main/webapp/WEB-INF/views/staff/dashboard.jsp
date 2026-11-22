<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Staff area - ReUseLoop</title>
</head>
<body>
    <h1>Staff area</h1>
    <p>
        Signed in as
        <strong><c:out value="${sessionScope.authUser.fullName}"/></strong>
        (<c:out value="${sessionScope.authUser.role.label}"/>).
    </p>

    <p>This area is restricted to STAFF and ADMIN roles by the server-side
       authorization filter. Department workflows arrive in later milestones.</p>

    <p>
        <a href="${pageContext.request.contextPath}/home">Home</a>
        <c:if test="${sessionScope.authUser.admin}">
            | <a href="${pageContext.request.contextPath}/admin/dashboard">Admin area</a>
        </c:if>
    </p>
</body>
</html>
