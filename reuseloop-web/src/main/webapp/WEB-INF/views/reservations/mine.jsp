<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - My Reservations</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>

<main>
    <h1>My Reservations</h1>

    <c:if test="${param.cancelled == '1'}">
        <p class="toast success">Reservation cancelled.</p>
    </c:if>
    <c:if test="${not empty param.error}">
        <p class="toast error"><c:out value="${param.error}"/></p>
    </c:if>

    <c:if test="${empty reservations}">
        <div class="empty">
            <p>You have no reservations yet.</p>
            <p><a href="${contextPath}/resources">Browse resources</a></p>
        </div>
    </c:if>

    <c:if test="${not empty reservations}">
        <div class="list">
            <c:forEach items="${reservations}" var="reservation">
                <div class="card" style="margin-bottom:0.75rem;">
                    <h2>
                        <a href="${contextPath}/resources/detail?id=${reservation.itemId}">
                            <c:out value="${reservation.itemTitle}"/>
                        </a>
                    </h2>
                    <div class="meta">
                        <span class="badge <c:out value="${reservation.statusValue}"/>"><c:out value="${reservation.statusValue}"/></span>
                        <span><strong>Created:</strong> <c:out value="${reservation.createdAt}"/></span>
                        <c:if test="${reservation.active}">
                            <span><strong>Expires:</strong> <c:out value="${reservation.expiresAt}"/></span>
                        </c:if>
                    </div>
                    <c:if test="${reservation.active}">
                        <form method="post" action="${contextPath}/reservations/cancel" style="display:inline;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                            <input type="hidden" name="id" value="${reservation.id}"/>
                            <button type="submit" class="btn-outline delete" onclick="return confirm('Cancel this reservation?')">Cancel reservation</button>
                        </form>
                    </c:if>
                </div>
            </c:forEach>
        </div>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
