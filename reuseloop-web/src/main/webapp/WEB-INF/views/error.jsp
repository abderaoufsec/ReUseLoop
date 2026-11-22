<%@ page contentType="text/html;charset=UTF-8" language="java" isErrorPage="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="status" value="${requestScope['jakarta.servlet.error.status_code']}"/>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Error - ReUseLoop</title>
</head>
<body>
    <h1>
        <c:choose>
            <c:when test="${status == 403}">Access denied</c:when>
            <c:when test="${status == 404}">Page not found</c:when>
            <c:when test="${status == 405}">Method not allowed</c:when>
            <c:when test="${status == 400}">Invalid request</c:when>
            <c:otherwise>Something went wrong</c:otherwise>
        </c:choose>
    </h1>

    <p>
        <c:choose>
            <c:when test="${status == 403}">
                Your account does not have permission to open this page.
            </c:when>
            <c:when test="${status == 404}">
                The page you requested does not exist.
            </c:when>
            <c:when test="${status == 405}">
                This action does not support that HTTP method.
            </c:when>
            <c:when test="${status == 400}">
                The request could not be processed. Please try again.
            </c:when>
            <c:otherwise>
                The request could not be completed. Please try again later.
            </c:otherwise>
        </c:choose>
    </p>

    <p>
        <a href="${pageContext.request.contextPath}/home">Home</a> |
        <a href="${pageContext.request.contextPath}/login">Sign in</a>
    </p>
</body>
</html>
