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

    <c:if test="${not empty sessionScope.flashPickupCode}">
        <div class="toast success">
            <p><strong>Your new pickup code:</strong>
                <code class="pickup-code"><c:out value="${sessionScope.flashPickupCode}"/></code></p>
            <p>Show this code to the owner or department staff when you collect the item.
                It is displayed only once; generate a new one if you lose it.</p>
        </div>
        <c:remove var="flashPickupCode" scope="session"/>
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
                        <c:if test="${reservation.fulfilled}">
                            <span><strong>Collected:</strong> <c:out value="${reservation.pickupConfirmedAt}"/></span>
                        </c:if>
                    </div>

                    <c:if test="${reservation.active}">
                        <c:if test="${reservation.pickupCodeSet}">
                            <p>
                                <span class="badge approved">pickup code ready</span>
                                Code expires: <c:out value="${reservation.pickupCodeExpiresAt}"/>.
                                <c:if test="${reservation.pickupCodeAttempts > 0}">
                                    Failed attempts: <c:out value="${reservation.pickupCodeAttempts}"/>.
                                </c:if>
                            </p>
                        </c:if>
                        <c:if test="${not reservation.pickupCodeSet}">
                            <p class="toast warn">No pickup code is active. Generate one to collect this item.</p>
                        </c:if>

                        <form method="post" action="${contextPath}/reservations/pickup-code" style="display:inline;">
                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                            <input type="hidden" name="id" value="${reservation.id}"/>
                            <button type="submit" class="btn secondary">
                                <c:choose>
                                    <c:when test="${reservation.pickupCodeSet}">Generate new pickup code</c:when>
                                    <c:otherwise>Generate pickup code</c:otherwise>
                                </c:choose>
                            </button>
                        </form>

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
