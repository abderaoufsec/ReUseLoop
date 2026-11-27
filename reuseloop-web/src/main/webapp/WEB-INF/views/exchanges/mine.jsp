<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - My Exchanges</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>
<c:set var="authUser" value="${sessionScope.authUser}"/>

<main>
    <h1>My Exchanges</h1>

    <c:if test="${empty exchanges}">
        <div class="empty">
            <p>No completed exchanges yet.</p>
            <p><a href="${contextPath}/resources">Browse resources</a></p>
        </div>
    </c:if>

    <c:if test="${not empty exchanges}">
        <div class="list">
            <c:forEach items="${exchanges}" var="exchange">
                <div class="card" style="margin-bottom:0.75rem;">
                    <h2>
                        <a href="${contextPath}/resources/detail?id=${exchange.itemId}">
                            <c:out value="${exchange.itemTitle}"/>
                        </a>
                    </h2>
                    <div class="meta">
                        <span class="badge fulfilled">completed</span>
                        <span><strong>Type:</strong> <c:out value="${exchange.exchangeType}"/></span>
                        <span><strong>Date:</strong> <c:out value="${exchange.exchangedAt}"/></span>
                        <span>
                            <strong>Your role:</strong>
                            <c:choose>
                                <c:when test="${exchange.ownerId == authUser.id}">owner</c:when>
                                <c:otherwise>recipient</c:otherwise>
                            </c:choose>
                        </span>
                    </div>
                    <div class="meta">
                        <span><strong>Owner:</strong> <c:out value="${exchange.ownerName}"/></span>
                        <span><strong>Recipient:</strong> <c:out value="${exchange.recipientName}"/></span>
                        <c:if test="${exchange.pickupCodeVerified}">
                            <span class="badge approved">pickup code verified</span>
                        </c:if>
                    </div>
                    <c:if test="${not empty exchange.notes}">
                        <p><c:out value="${exchange.notes}"/></p>
                    </c:if>
                </div>
            </c:forEach>
        </div>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
