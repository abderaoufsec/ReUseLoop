<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Resource Details</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>
<c:set var="authUser" value="${sessionScope.authUser}"/>
<c:set var="canManage" value="${authUser.admin or authUser.id == resource.ownerId or (authUser.staffOrAdmin and authUser.department == resource.ownerDepartment)}"/>
<c:set var="isOwner" value="${authUser.id == resource.ownerId}"/>
<c:set var="canClaim" value="${not isOwner and resource.available and empty activeReservation and empty myReservation and empty myClaim}"/>
<c:set var="canFulfil" value="${canManage and not empty activeReservation and authUser.id != activeReservation.userId}"/>

<main>
    <h1>Resource Details</h1>

    <c:if test="${param.reserved == '1'}">
        <p class="toast success">Reserved. Please collect the resource within 48 hours.</p>
    </c:if>
    <c:if test="${param.waitlisted == '1'}">
        <p class="toast warn">The resource is currently reserved. You have been added to the waiting list.</p>
    </c:if>
    <c:if test="${param.fulfilled == '1'}">
        <p class="toast success">Pickup confirmed. The exchange has been recorded.</p>
    </c:if>
    <c:if test="${param.cancelled == '1'}">
        <p class="toast success">Reservation cancelled.</p>
    </c:if>
    <c:if test="${not empty param.fulfilError}">
        <p class="toast error"><c:out value="${param.fulfilError}"/></p>
    </c:if>
    <c:if test="${not empty param.claimError}">
        <p class="toast error"><c:out value="${param.claimError}"/></p>
    </c:if>
    <c:if test="${not empty param.deleteRejected}">
        <p class="toast error">This resource cannot be deleted because it has active reservations, pending waitlist claims or completed exchange history.</p>
    </c:if>

    <c:if test="${not empty sessionScope.flashPickupCode}">
        <div class="toast success">
            <p><strong>Your pickup code:</strong>
                <code class="pickup-code"><c:out value="${sessionScope.flashPickupCode}"/></code></p>
            <p>Show this code to the owner or department staff when you collect the item.
                It is displayed only once; generate a new one from My Reservations if you lose it.</p>
        </div>
        <c:remove var="flashPickupCode" scope="session"/>
    </c:if>

    <a href="${contextPath}/resources">&larr; Back to browse</a>

    <div class="toolbar" style="border-bottom:none; margin-top:1rem;">
        <c:if test="${canManage}">
            <a href="${contextPath}/resources/edit?id=${resource.id}" class="btn">Edit</a>
            <form class="delete-form" method="post" action="${contextPath}/resources/delete" style="display:inline;">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                <input type="hidden" name="id" value="${resource.id}"/>
                <button type="submit" class="btn-outline delete" onclick="return confirm('Delete this resource?')">Delete</button>
            </form>
            <a href="${contextPath}/claims/queue?itemId=${resource.id}" class="btn secondary">Manage waiting list (${pendingCount})</a>
        </c:if>
    </div>

    <div class="grid" style="max-width: 900px;">
        <div class="card" style="grid-column: 1 / -1;">
            <c:if test="${not empty resource.imageUrl}">
                <img src="${contextPath}/images/<c:out value='${resource.imageUrl}'/>" alt="<c:out value="${resource.title}"/>">
            </c:if>
            <h2><c:out value="${resource.title}"/></h2>
            <div class="meta">
                <span><strong>Category:</strong> <c:out value="${resource.categoryName}"/></span>
                <span><strong>Condition:</strong> <c:out value="${resource.itemCondition}"/></span>
                <span class="badge <c:out value="${resource.status}"/>"><c:out value="${resource.status}"/></span>
                <span><strong>Quantity:</strong> <c:out value="${resource.quantity}"/></span>
                <span><strong>Location:</strong> <c:out value="${resource.location}"/></span>
                <span><strong>Owner department:</strong> <c:out value="${resource.ownerDepartment}"/></span>
                <span><strong>Published:</strong> <c:out value="${resource.createdAt}"/></span>
            </div>
            <p><strong>Description:</strong></p>
            <p><c:out value="${resource.description}"/></p>
        </div>
    </div>

    <div class="card" style="max-width: 900px; margin-top: 1.25rem;">
        <h2>Borrowing</h2>

        <c:if test="${not empty activeReservation}">
            <p>
                <span class="badge active">active reservation</span>
                <strong>Reserved by:</strong> <c:out value="${activeReservation.claimantName}"/>
                <strong>until</strong> <c:out value="${activeReservation.expiresAt}"/>
            </p>
            <p>
                <c:choose>
                    <c:when test="${activeReservation.pickupCodeSet}">
                        <span class="badge approved">pickup code ready</span>
                        expires <c:out value="${activeReservation.pickupCodeExpiresAt}"/>.
                    </c:when>
                    <c:otherwise>
                        <span class="badge pending">no pickup code yet</span>
                    </c:otherwise>
                </c:choose>
            </p>
        </c:if>

        <c:if test="${not empty myClaim and myClaim.pending}">
            <p>
                <span class="badge pending">waiting list</span>
                You are position <strong><c:out value="${queuePosition}"/></strong>
                of <strong><c:out value="${pendingCount}"/></strong>.
                You will be promoted automatically when the item becomes free.
            </p>
            <form method="post" action="${contextPath}/claims/cancel" style="display:inline;">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                <input type="hidden" name="id" value="${myClaim.id}"/>
                <button type="submit" class="btn-outline">Leave waiting list</button>
            </form>
        </c:if>

        <c:if test="${canClaim}">
            <form method="post" action="${contextPath}/resources/claim">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                <input type="hidden" name="id" value="${resource.id}"/>
                <label for="message">Message to the owner (optional)</label>
                <textarea id="message" name="message" rows="3" maxlength="1000" style="width:100%; max-width:600px;"></textarea>
                <button type="submit" class="btn">Reserve this resource</button>
            </form>
        </c:if>

        <c:if test="${isOwner}">
            <p>You cannot reserve your own resource.</p>
        </c:if>

        <c:if test="${resource.claimed}">
            <p class="toast success">This resource has been collected. The exchange is recorded in the audit history.</p>
        </c:if>

        <c:if test="${not resource.available and not resource.claimed and empty activeReservation and empty myClaim and not isOwner}">
            <p class="toast warn">This resource is not currently reservable.</p>
        </c:if>

        <c:if test="${not empty myReservation and myReservation.active}">
            <p>This is your reservation. Generate a pickup code and show it to the owner when you collect the item.</p>
            <form method="post" action="${contextPath}/reservations/pickup-code" style="display:inline;">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                <input type="hidden" name="id" value="${myReservation.id}"/>
                <button type="submit" class="btn secondary">
                    <c:choose>
                        <c:when test="${myReservation.pickupCodeSet}">Generate new pickup code</c:when>
                        <c:otherwise>Generate pickup code</c:otherwise>
                    </c:choose>
                </button>
            </form>
            <form method="post" action="${contextPath}/reservations/cancel" style="display:inline;">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                <input type="hidden" name="id" value="${myReservation.id}"/>
                <button type="submit" class="btn-outline delete" onclick="return confirm('Cancel your reservation?')">Cancel my reservation</button>
            </form>
        </c:if>

        <c:if test="${canFulfil}">
            <div style="border-top:1px solid #ddd; margin-top:1rem; padding-top:1rem;">
                <h3>Confirm pickup</h3>
                <p>Verify the recipient's one-time code before handing over the item.
                    After <strong>5</strong> incorrect attempts the recipient must generate a new code.</p>
                <form method="post" action="${contextPath}/exchanges/fulfil">
                    <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                    <input type="hidden" name="id" value="${activeReservation.id}"/>
                    <input type="hidden" name="itemId" value="${resource.id}"/>
                    <label for="pickupCode">Pickup code</label>
                    <input id="pickupCode" name="pickupCode" type="text" maxlength="32"
                           autocomplete="off" required placeholder="ABCD-EFGH-JK"/>
                    <label for="notes">Handover notes (optional)</label>
                    <textarea id="notes" name="notes" rows="2" maxlength="1000" style="width:100%; max-width:600px;"></textarea>
                    <button type="submit" class="btn" onclick="return confirm('Confirm this pickup and mark the item as claimed?')">Confirm pickup</button>
                </form>
            </div>
        </c:if>
    </div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
