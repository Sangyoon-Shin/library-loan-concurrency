/*
 * 오픈SW 도서관 화면. 빌드 도구 없이 Spring Boot 가 /static 으로 서빙한다.
 * 해시 라우팅(#/search?q=...) 으로 페이지를 바꾸고, 모든 데이터는 /api/** REST 호출로 가져온다.
 *
 * 로그인: 백엔드가 아직 토큰을 발급하지 않으므로 로그인 응답의 회원 정보를
 * localStorage 에 두고 memberId 를 API 에 넘긴다. 데모용이며 실제 서비스라면 JWT 등으로 바꿔야 한다.
 */
(() => {
	"use strict";

	// ---------- HTML 조립 (기본이 escape, raw() 만 그대로 삽입) ----------
	class Raw {
		constructor(value) { this.value = value; }
		toString() { return this.value; }
	}
	const raw = (value) => new Raw(value);
	const escapeHtml = (value) => String(value)
		.replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;")
		.replaceAll('"', "&quot;").replaceAll("'", "&#39;");
	const render = (value) => {
		if (value === null || value === undefined || value === false) return "";
		if (value instanceof Raw) return value.value;
		if (Array.isArray(value)) return value.map(render).join("");
		return escapeHtml(value);
	};
	const html = (strings, ...values) =>
		raw(strings.reduce((out, s, i) => out + s + (i < values.length ? render(values[i]) : ""), ""));

	// ---------- API ----------
	class ApiError extends Error {
		constructor(status, code, message) {
			super(message);
			this.status = status;
			this.code = code;
		}
	}

	async function api(method, path, body) {
		let response;
		try {
			response = await fetch(path, {
				method,
				headers: body === undefined ? {} : { "Content-Type": "application/json" },
				body: body === undefined ? undefined : JSON.stringify(body),
			});
		} catch {
			throw new ApiError(0, "NETWORK", "서버에 연결할 수 없습니다. 서버가 실행 중인지 확인해 주세요.");
		}
		if (response.status === 204) return null;
		const data = await response.json().catch(() => null);
		if (!response.ok) {
			throw new ApiError(response.status, data?.code ?? "UNKNOWN", data?.message ?? `요청에 실패했습니다 (${response.status})`);
		}
		return data;
	}

	/** Spring Data Page 응답. Boot 버전에 따라 {content, page: {...}} 또는 {content, totalPages, ...} 형태. */
	const pageInfo = (page) => ({
		content: page.content ?? [],
		number: page.page?.number ?? page.number ?? 0,
		size: page.page?.size ?? page.size ?? 0,
		totalElements: page.page?.totalElements ?? page.totalElements ?? 0,
		totalPages: page.page?.totalPages ?? page.totalPages ?? 0,
	});

	// ---------- 상태 ----------
	const STORAGE_KEY = "opensw-library.member";
	const store = {
		get() {
			try { return JSON.parse(localStorage.getItem(STORAGE_KEY)); } catch { return null; }
		},
		set(member) {
			try { localStorage.setItem(STORAGE_KEY, JSON.stringify(member)); } catch { /* 저장 불가 환경 */ }
		},
		clear() {
			try { localStorage.removeItem(STORAGE_KEY); } catch { /* 저장 불가 환경 */ }
		},
	};
	const state = { member: store.get(), policy: null };

	async function loadPolicy() {
		if (!state.policy) {
			state.policy = await api("GET", "/api/loans/policy").catch(() => ({ periodDays: 14, maxPerMember: 3, today: null }));
		}
		return state.policy;
	}

	async function refreshMember() {
		if (!state.member) return null;
		try {
			const member = await api("GET", `/api/members/${state.member.id}`);
			if (member.status !== "ACTIVE") throw new ApiError(409, "MEMBER_WITHDRAWN", "탈퇴한 회원입니다.");
			state.member = member;
			store.set(member);
		} catch (e) {
			if (e.status === 404 || e.code === "MEMBER_WITHDRAWN") logout(false);
		}
		renderAccountNav();
		return state.member;
	}

	function logout(notify = true) {
		state.member = null;
		store.clear();
		renderAccountNav();
		if (notify) {
			toast("로그아웃되었습니다.");
			navigate("#/");
		}
	}

	// ---------- 날짜 ----------
	const today = () => {
		if (state.policy?.today) return parseDate(state.policy.today);
		const now = new Date();
		return new Date(now.getFullYear(), now.getMonth(), now.getDate());
	};
	const parseDate = (value) => {
		const [y, m, d] = String(value).slice(0, 10).split("-").map(Number);
		return new Date(y, m - 1, d);
	};
	const formatDate = (value) => {
		if (!value) return "-";
		const date = value instanceof Date ? value : parseDate(value);
		return `${date.getFullYear()}.${String(date.getMonth() + 1).padStart(2, "0")}.${String(date.getDate()).padStart(2, "0")}`;
	};
	const addDays = (date, days) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
	const daysBetween = (from, to) => Math.round((to - from) / 86_400_000);

	// ---------- 공통 UI ----------
	const app = document.getElementById("app");

	function toast(message, type = "") {
		const region = document.getElementById("toast-region");
		const el = document.createElement("div");
		el.className = `toast ${type}`;
		el.textContent = message;
		region.append(el);
		setTimeout(() => el.remove(), 3200);
	}

	function confirmDialog({ title, body, confirmText = "확인", danger = false }) {
		return new Promise((resolve) => {
			const dialog = document.createElement("dialog");
			dialog.innerHTML = render(html`
				<div class="dialog-body"><h3>${title}</h3>${body}</div>
				<div class="dialog-actions">
					<button class="btn btn-ghost" value="cancel">취소</button>
					<button class="btn ${danger ? "btn-danger" : "btn-primary"}" value="ok">${confirmText}</button>
				</div>`);
			dialog.addEventListener("click", (event) => {
				const button = event.target.closest("button[value]");
				if (button) dialog.close(button.value);
				else if (event.target === dialog) dialog.close("cancel");
			});
			dialog.addEventListener("close", () => {
				resolve(dialog.returnValue === "ok");
				dialog.remove();
			});
			document.body.append(dialog);
			dialog.showModal();
			dialog.querySelector('button[value="ok"]').focus();
		});
	}

	const COVER_COLORS = ["#1f4e3d", "#6b2f2f", "#2c4a6b", "#5a4a2a", "#3f3a63", "#2d5f5d", "#7a4b1c", "#4b5d2a"];
	function cover(book) {
		const seed = [...String(book.isbn ?? book.title ?? "")].reduce((sum, ch) => sum + ch.charCodeAt(0), 0);
		const fallback = html`<div class="cover-fallback" style="background:${COVER_COLORS[seed % COVER_COLORS.length]}">
			<span class="t">${book.title}</span><span class="a">${book.author ?? ""}</span></div>`;
		if (!book.thumbnailUrl) return html`<div class="cover">${fallback}</div>`;
		return html`<div class="cover">${fallback}<img src="${book.thumbnailUrl}" alt="" loading="lazy"
			onerror="this.remove()"></div>`;
	}

	function availability(book) {
		if (book.availableQuantity > 0) {
			return html`<span class="badge badge-ok">대출가능 ${book.availableQuantity}/${book.totalQuantity}</span>`;
		}
		return html`<span class="badge badge-danger">대출중 0/${book.totalQuantity}</span>`;
	}

	function stars(rating) {
		const full = Math.round(rating);
		return html`<span class="stars" aria-label="5점 만점에 ${rating.toFixed(1)}점">${"★".repeat(full)}<span class="off">${"★".repeat(5 - full)}</span></span>`;
	}

	const loadingView = () => html`<div class="loading">불러오는 중…</div>`;
	const emptyView = (title, text = "") => html`<div class="empty"><strong>${title}</strong>${text}</div>`;

	function errorView(error) {
		return html`<div class="card card-pad">${emptyView("화면을 불러오지 못했습니다", error.message)}</div>`;
	}

	function requireLogin(next) {
		if (state.member) return true;
		toast("로그인이 필요한 서비스입니다.");
		navigate(`#/login?next=${encodeURIComponent(next ?? location.hash)}`);
		return false;
	}

	// ---------- 대출 / 반납 ----------
	async function borrow(book) {
		if (!requireLogin()) return false;
		const policy = await loadPolicy();
		const due = addDays(today(), policy.periodDays);
		const ok = await confirmDialog({
			title: "도서를 대출하시겠습니까?",
			confirmText: "대출하기",
			body: html`
				<div class="dialog-book">${cover(book)}<div><strong>${book.title}</strong><small>${book.author}</small></div></div>
				<p>반납 예정일은 <strong>${formatDate(due)}</strong> (${policy.periodDays}일) 입니다.</p>`,
		});
		if (!ok) return false;
		try {
			const loan = await api("POST", "/api/loans", { memberId: state.member.id, bookId: book.id });
			toast(`대출되었습니다. 반납 예정일 ${formatDate(loan.dueDate)}`, "success");
			await refreshMember();
			return true;
		} catch (e) {
			toast(e.message, "error");
			return false;
		}
	}

	async function returnLoan(loan) {
		const ok = await confirmDialog({
			title: "도서를 반납하시겠습니까?",
			confirmText: "반납하기",
			body: html`<div class="dialog-book">${cover(loan)}<div><strong>${loan.title}</strong>
				<small>대출일 ${formatDate(loan.loanedAt)} · 반납예정 ${formatDate(loan.dueDate)}</small></div></div>`,
		});
		if (!ok) return false;
		try {
			await api("POST", `/api/loans/${loan.id}/return`);
			toast("반납되었습니다.", "success");
			await refreshMember();
			return true;
		} catch (e) {
			toast(e.message, "error");
			return false;
		}
	}

	// ---------- 페이지: 홈 ----------
	const QUICK_LINKS = [
		{ href: "#/search", title: "자료검색", sub: "소장 도서 찾기", icon: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>' },
		{ href: "#/my", title: "대출현황", sub: "대출·반납·연체", icon: '<path d="M4 5h6a3 3 0 0 1 3 3v12a2 2 0 0 0-2-2H4z"/><path d="M20 5h-4a3 3 0 0 0-3 3v12a2 2 0 0 1 2-2h5z"/>' },
		{ href: "#/search?sort=new", title: "신착도서", sub: "새로 들어온 책", icon: '<path d="M12 3v18M3 12h18"/>' },
		{ href: "#/guide", title: "이용안내", sub: "대출 규정", icon: '<circle cx="12" cy="12" r="9"/><path d="M12 8h.01M11 12h1v5h1"/>' },
	];
	const POPULAR_KEYWORDS = ["자바", "스프링", "파이썬", "데이터베이스", "알고리즘"];

	async function homePage() {
		const [policy, recommended, newest] = await Promise.all([
			loadPolicy(),
			api("GET", "/api/books/recommendations?size=10").catch(() => []),
			api("GET", "/api/books?size=10&sort=id,desc").then(pageInfo).catch(() => pageInfo({})),
		]);
		const member = state.member;
		const shelf = (books) => books.length
			? html`<div class="shelf">${books.map((book) => html`
				<a class="shelf-item" href="#/book/${book.id}">${cover(book)}
					<div><div class="title">${book.title}</div><div class="author">${book.author}</div></div>
				</a>`)}</div>`
			: html`<div class="card">${emptyView("아직 소장 도서가 없습니다", raw('<br><a class="btn btn-outline btn-sm" style="margin-top:12px" href="#/admin">도서 적재하러 가기</a>'))}</div>`;

		return html`
			<section class="hero">
				<h1>읽고 싶은 책을 찾아보세요</h1>
				<p>오픈SW 도서관 소장 자료를 검색하고 바로 대출할 수 있습니다.</p>
				<form class="hero-search" data-search>
					<input type="search" name="q" placeholder="도서명을 입력하세요" aria-label="도서명" autocomplete="off">
					<button type="submit"><svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></svg>검색</button>
				</form>
				<div class="hero-tags"><span>인기 검색어</span>
					${POPULAR_KEYWORDS.map((k) => html`<a href="#/search?q=${encodeURIComponent(k)}">${k}</a>`)}
				</div>
			</section>

			<div class="quick-grid">
				${QUICK_LINKS.map((q) => html`<a class="card quick" href="${q.href}">
					<span class="quick-icon"><svg viewBox="0 0 24 24" aria-hidden="true">${raw(q.icon)}</svg></span>
					<span><strong>${q.title}</strong><small>${q.sub}</small></span></a>`)}
			</div>

			<div class="home-cols">
				<div>
					<section class="section">
						<div class="section-head"><h2>사서 추천 도서</h2><a href="#/" data-action="reload">다른 추천 보기 ↻</a></div>
						${shelf(recommended)}
					</section>
					<section class="section">
						<div class="section-head"><h2>신착 도서</h2><a href="#/search?sort=new">더보기 ›</a></div>
						${shelf(newest.content)}
					</section>
				</div>
				<aside>
					<section class="section">
						<div class="section-head"><h2>나의 이용현황</h2></div>
						<div class="card my-summary">
							${member ? html`
								<h3>${member.name} 님</h3>
								<p class="muted" style="font-size:13px">대출 중 ${member.activeLoanCount}권 · 대출 가능 ${member.remainingLoanCount}권</p>
								<div class="meter"><span style="width:${(member.activeLoanCount / member.maxLoanCount) * 100}%"></span></div>
								<a class="btn btn-primary btn-block" style="margin-top:14px" href="#/my">내 서재 바로가기</a>`
							: html`
								<h3>로그인하고 대출하세요</h3>
								<p class="muted" style="font-size:13.5px;margin-top:4px">회원은 1인 ${policy.maxPerMember}권까지 ${policy.periodDays}일간 대출할 수 있습니다.</p>
								<a class="btn btn-primary btn-block" style="margin-top:16px" href="#/login">로그인</a>
								<a class="btn btn-ghost btn-block" style="margin-top:8px" href="#/signup">회원가입</a>`}
						</div>
					</section>
					<section class="section">
						<div class="section-head"><h2>대출 규정</h2><a href="#/guide">자세히 ›</a></div>
						<ul class="card notice-list">
							<li><span>1인 최대 대출</span><strong>${policy.maxPerMember}권</strong></li>
							<li><span>대출 기간</span><strong>${policy.periodDays}일</strong></li>
							<li><span>연체 시</span><strong>반납 전까지 대출 정지</strong></li>
						</ul>
					</section>
				</aside>
			</div>`;
	}

	// ---------- 페이지: 검색 ----------
	const SORTS = { relevance: { label: "기본순", sort: "" }, new: { label: "신착순", sort: "id,desc" },
		title: { label: "서명순", sort: "title,asc" }, year: { label: "발행년순", sort: "publishedYear,desc" } };
	const PAGE_SIZE = 20;

	async function searchPage(params) {
		const q = (params.get("q") ?? "").trim();
		const sortKey = SORTS[params.get("sort")] ? params.get("sort") : "relevance";
		const availableOnly = params.get("available") === "1";
		const pageNumber = Math.max(1, Number(params.get("page")) || 1);

		const query = new URLSearchParams({ size: PAGE_SIZE, page: pageNumber - 1 });
		if (q) query.set("query", q);
		if (availableOnly) query.set("available", "true");
		if (SORTS[sortKey].sort) query.set("sort", SORTS[sortKey].sort);
		const page = pageInfo(await api("GET", `/api/books?${query}`));

		const link = (changes) => {
			const next = new URLSearchParams(params);
			Object.entries(changes).forEach(([k, v]) => (v === null || v === "" ? next.delete(k) : next.set(k, v)));
			return `#/search?${next}`;
		};

		const results = page.content.length
			? html`<ul class="card result-list">${page.content.map((book) => html`
				<li class="result">
					<a href="#/book/${book.id}">${cover(book)}</a>
					<div>
						<h3><a href="#/book/${book.id}">${book.title}</a></h3>
						<div class="meta"><span>${book.author}</span>${book.publisher ? html`<span>${book.publisher}</span>` : ""}${book.publishedYear ? html`<span>${book.publishedYear}</span>` : ""}</div>
						<div class="holding">${availability(book)}<span class="muted">ISBN ${book.isbn}</span></div>
					</div>
					<div class="result-actions">
						<button class="btn btn-primary btn-sm" data-action="borrow" data-book="${book.id}" ${book.availableQuantity > 0 ? "" : "disabled"}>대출하기</button>
						<a class="btn btn-ghost btn-sm" href="#/book/${book.id}">상세보기</a>
					</div>
				</li>`)}</ul>`
			: html`<div class="card">${emptyView(q ? `'${q}' 에 대한 검색 결과가 없습니다` : "소장 도서가 없습니다", "다른 검색어로 다시 시도해 보세요.")}</div>`;

		app._books = new Map(page.content.map((book) => [String(book.id), book]));

		return html`
			<div class="page-title">
				<h1>${q ? html`'${q}' 검색 결과` : "전체 자료"}</h1>
				<span class="breadcrumb"><a href="#/">홈</a> › 자료검색</span>
			</div>
			<div class="search-layout">
				<aside class="card facet">
					<form data-search>
						<div class="field" style="margin-bottom:10px"><label for="facet-q">도서명</label>
							<input id="facet-q" type="search" name="q" value="${q}" placeholder="검색어"></div>
						<button class="btn btn-primary btn-sm btn-block">검색</button>
					</form>
					<hr>
					<h3>소장 상태</h3>
					<label><input type="checkbox" data-href-on="${link({ available: 1, page: null })}" data-href-off="${link({ available: null, page: null })}" ${availableOnly ? "checked" : ""}> 대출 가능 도서만</label>
				</aside>
				<section>
					<div class="card result-bar">
						<span>총 <strong>${page.totalElements.toLocaleString()}</strong>건</span>
						<label>정렬 <select data-sort>${Object.entries(SORTS).map(([key, s]) => html`
							<option value="${link({ sort: key === "relevance" ? null : key, page: null })}" ${key === sortKey ? "selected" : ""}>${s.label}</option>`)}
						</select></label>
					</div>
					${results}
					${pager(pageNumber, page.totalPages, (n) => link({ page: n }))}
				</section>
			</div>`;
	}

	function pager(current, total, href) {
		if (total <= 1) return "";
		const from = Math.max(1, current - 2);
		const to = Math.min(total, from + 4);
		const items = [];
		if (current > 1) items.push(html`<a href="${href(current - 1)}" aria-label="이전 페이지">‹</a>`);
		if (from > 1) items.push(html`<a href="${href(1)}">1</a>`, from > 2 ? html`<span class="gap">…</span>` : "");
		for (let n = from; n <= to; n++) {
			items.push(n === current ? html`<span class="current" aria-current="page">${n}</span>` : html`<a href="${href(n)}">${n}</a>`);
		}
		if (to < total) items.push(to < total - 1 ? html`<span class="gap">…</span>` : "", html`<a href="${href(total)}">${total}</a>`);
		if (current < total) items.push(html`<a href="${href(current + 1)}" aria-label="다음 페이지">›</a>`);
		return html`<nav class="pager" aria-label="페이지">${items}</nav>`;
	}

	// ---------- 페이지: 도서 상세 ----------
	async function bookPage(id) {
		const [book, reviews] = await Promise.all([
			api("GET", `/api/books/${id}`),
			api("GET", `/api/books/${id}/reviews`).catch(() => []),
		]);
		app._books = new Map([[String(book.id), book]]);
		const average = reviews.length ? reviews.reduce((sum, r) => sum + r.rating, 0) / reviews.length : 0;
		const mine = state.member && reviews.find((r) => r.memberId === state.member.id);
		const onLoan = book.totalQuantity - book.availableQuantity;

		return html`
			<div class="page-title"><span class="breadcrumb"><a href="#/">홈</a> › <a href="#/search">자료검색</a> › 상세정보</span></div>
			<article class="card detail">
				${cover(book)}
				<div>
					${availability(book)}
					<h1 style="margin-top:10px">${book.title}</h1>
					<p class="author-line">${book.author}${book.publisher ? ` · ${book.publisher}` : ""}${book.publishedYear ? ` · ${book.publishedYear}` : ""}</p>
					<dl class="spec">
						<dt>ISBN</dt><dd>${book.isbn}</dd>
						<dt>저자</dt><dd>${book.author}</dd>
						<dt>발행처</dt><dd>${book.publisher ?? "-"}</dd>
						<dt>발행년도</dt><dd>${book.publishedYear ?? "-"}</dd>
						<dt>이용자 평점</dt><dd>${reviews.length ? html`<span class="rating-inline">${stars(average)} <strong>${average.toFixed(1)}</strong> <span class="muted">(${reviews.length}명)</span></span>` : html`<span class="muted">아직 평가가 없습니다</span>`}</dd>
					</dl>
					<button class="btn btn-primary btn-lg" data-action="borrow" data-book="${book.id}" ${book.availableQuantity > 0 ? "" : "disabled"}>
						${book.availableQuantity > 0 ? "대출하기" : "대출 가능한 재고가 없습니다"}</button>
				</div>
			</article>

			<section class="section">
				<div class="section-head"><h2>소장 정보</h2></div>
				<div class="card" style="overflow-x:auto">
					<table class="holding-table">
						<thead><tr><th>소장처</th><th>총 소장</th><th>대출 중</th><th>대출 가능</th><th>상태</th></tr></thead>
						<tbody><tr><td>오픈SW 도서관 종합자료실</td><td>${book.totalQuantity}권</td><td>${onLoan}권</td><td>${book.availableQuantity}권</td><td>${availability(book)}</td></tr></tbody>
					</table>
				</div>
			</section>

			<section class="section">
				<div class="section-head"><h2>이용자 서평</h2></div>
				<div class="card">
					${reviews.length ? html`
						<div class="review-summary">
							<span class="review-score">${average.toFixed(1)}</span>
							<div>${stars(average)}<p class="muted" style="font-size:13px">${reviews.length}개의 서평</p></div>
						</div>
						<ul class="review-list">${reviews.map((r) => html`
							<li class="review">
								<div class="review-head">
									<span><span class="who">${r.writer}</span> ${stars(r.rating)}</span>
									<span>
										<span class="date">${formatDate(r.createdAt)}</span>
										${state.member && r.memberId === state.member.id ? html` <button class="btn btn-ghost btn-sm" data-action="delete-review" data-review="${r.id}">삭제</button>` : ""}
									</span>
								</div>
								${r.comment ? html`<p>${r.comment}</p>` : ""}
							</li>`)}</ul>`
					: emptyView("첫 번째 서평을 남겨 주세요", "")}
					${reviewForm(book, mine)}
				</div>
			</section>`;
	}

	function reviewForm(book, mine) {
		if (!state.member) {
			return html`<div class="review-form"><p class="muted">서평을 작성하려면 <a href="#/login?next=${encodeURIComponent(`#/book/${book.id}`)}" style="color:var(--green-800);font-weight:700">로그인</a>해 주세요.</p></div>`;
		}
		if (mine) return html`<div class="review-form"><p class="muted">이 도서에 서평을 이미 작성했습니다. 다시 쓰려면 기존 서평을 삭제해 주세요.</p></div>`;
		return html`
			<form class="review-form" data-form="review" data-book="${book.id}">
				<div class="field">
					<label>평점</label>
					<div class="star-input" role="radiogroup" aria-label="평점">
						${[5, 4, 3, 2, 1].map((n) => html`<input type="radio" id="star-${n}" name="rating" value="${n}" ${n === 5 ? "checked" : ""}><label for="star-${n}" title="${n}점">★</label>`)}
					</div>
				</div>
				<div class="field">
					<label for="review-comment">서평</label>
					<textarea id="review-comment" name="comment" rows="3" maxlength="1000" placeholder="책에 대한 생각을 자유롭게 남겨 주세요."></textarea>
				</div>
				<button class="btn btn-primary">서평 등록</button>
			</form>`;
	}

	// ---------- 페이지: 로그인 / 회원가입 ----------
	function loginPage(params) {
		if (state.member) {
			navigate("#/my", true);
			return null;
		}
		return html`
			<div class="auth-wrap"><div class="card">
				<h1>로그인</h1>
				<p class="sub">오픈SW 도서관 회원 서비스</p>
				<form data-form="login" data-next="${params.get("next") ?? "#/"}">
					<div class="form-error" hidden></div>
					<div class="field"><label for="login-id">아이디</label><input id="login-id" name="loginId" required autocomplete="username" autofocus></div>
					<div class="field"><label for="login-pw">비밀번호</label><input id="login-pw" name="password" type="password" required autocomplete="current-password"></div>
					<button class="btn btn-primary btn-lg btn-block">로그인</button>
				</form>
				<p class="auth-foot">아직 회원이 아니신가요? <a href="#/signup">회원가입</a></p>
			</div></div>`;
	}

	function signupPage() {
		return html`
			<div class="auth-wrap"><div class="card">
				<h1>회원가입</h1>
				<p class="sub">가입 즉시 도서를 대출할 수 있습니다.</p>
				<form data-form="signup">
					<div class="form-error" hidden></div>
					<div class="field"><label for="su-id">아이디</label><input id="su-id" name="loginId" required maxlength="50" autocomplete="username"></div>
					<div class="field"><label for="su-pw">비밀번호</label><input id="su-pw" name="password" type="password" required minlength="4" maxlength="64" autocomplete="new-password"><span class="hint">4자 이상</span></div>
					<div class="field"><label for="su-pw2">비밀번호 확인</label><input id="su-pw2" name="passwordConfirm" type="password" required autocomplete="new-password"></div>
					<div class="field"><label for="su-name">이름</label><input id="su-name" name="name" required maxlength="50" autocomplete="name"></div>
					<div class="field"><label for="su-email">이메일</label><input id="su-email" name="email" type="email" required maxlength="100" autocomplete="email"></div>
					<button class="btn btn-primary btn-lg btn-block">가입하기</button>
				</form>
				<p class="auth-foot">이미 회원이신가요? <a href="#/login">로그인</a></p>
			</div></div>`;
	}

	// ---------- 페이지: 내 서재 ----------
	async function myPage(params) {
		if (!requireLogin("#/my")) return null;
		const tab = ["history", "profile"].includes(params.get("tab")) ? params.get("tab") : "loans";
		const [member, policy, loans] = await Promise.all([
			refreshMember(),
			loadPolicy(),
			api("GET", `/api/members/${state.member.id}/loans`),
		]);
		if (!member) return null;
		const active = loans.filter((l) => l.status === "LOANED");
		const history = loans.filter((l) => l.status === "RETURNED");
		const overdue = active.filter((l) => l.overdueDays > 0);
		app._loans = new Map(loans.map((l) => [String(l.id), l]));

		const dday = (loan) => {
			const left = daysBetween(today(), parseDate(loan.dueDate));
			if (loan.overdueDays > 0) return html`<span class="dday late">${loan.overdueDays}일 연체</span>`;
			if (left === 0) return html`<span class="dday soon">D-DAY</span>`;
			return html`<span class="dday ${left <= 2 ? "soon" : ""}">D-${left}</span>`;
		};
		const bookCell = (loan) => html`<div class="loan-book">${cover(loan)}<div><a href="#/book/${loan.bookId}">${loan.title}</a><div class="muted" style="font-size:12.5px">${loan.author ?? ""}</div></div></div>`;

		const tabs = html`<div class="tabs" role="tablist">
			<button class="${tab === "loans" ? "active" : ""}" data-href="#/my">대출 중 <span class="count">${active.length}</span></button>
			<button class="${tab === "history" ? "active" : ""}" data-href="#/my?tab=history">대출 이력 <span class="count">${history.length}</span></button>
			<button class="${tab === "profile" ? "active" : ""}" data-href="#/my?tab=profile">회원정보</button>
		</div>`;

		let body;
		if (tab === "loans") {
			body = active.length ? html`<div style="overflow-x:auto"><table class="loan-table">
				<thead><tr><th>도서</th><th>대출일</th><th>반납예정일</th><th>상태</th><th></th></tr></thead>
				<tbody>${active.map((loan) => html`<tr>
					<td>${bookCell(loan)}</td>
					<td data-label="대출일">${formatDate(loan.loanedAt)}</td>
					<td data-label="반납예정일">${formatDate(loan.dueDate)}</td>
					<td data-label="상태">${dday(loan)}</td>
					<td><button class="btn btn-outline btn-sm" data-action="return" data-loan="${loan.id}">반납</button></td>
				</tr>`)}</tbody></table></div>`
				: emptyView("대출 중인 도서가 없습니다", raw('<br><a class="btn btn-outline btn-sm" style="margin-top:12px" href="#/search">자료 검색하기</a>'));
		} else if (tab === "history") {
			body = history.length ? html`<div style="overflow-x:auto"><table class="loan-table">
				<thead><tr><th>도서</th><th>대출일</th><th>반납예정일</th><th>반납일</th><th>상태</th></tr></thead>
				<tbody>${history.map((loan) => {
					const late = daysBetween(parseDate(loan.dueDate), parseDate(loan.returnedAt));
					return html`<tr>
						<td>${bookCell(loan)}</td>
						<td data-label="대출일">${formatDate(loan.loanedAt)}</td>
						<td data-label="반납예정일">${formatDate(loan.dueDate)}</td>
						<td data-label="반납일">${formatDate(loan.returnedAt)}</td>
						<td data-label="상태">${late > 0 ? html`<span class="badge badge-warn">${late}일 연체 반납</span>` : html`<span class="badge badge-muted">반납완료</span>`}</td>
					</tr>`;
				})}</tbody></table></div>`
				: emptyView("대출 이력이 없습니다");
		} else {
			body = html`<div class="card-pad">
				<form data-form="profile" style="max-width:480px">
					<div class="field"><label>아이디</label><input value="${member.loginId}" disabled></div>
					<div class="form-row">
						<div class="field"><label for="pf-name">이름</label><input id="pf-name" name="name" value="${member.name}" required maxlength="50"></div>
						<div class="field"><label for="pf-email">이메일</label><input id="pf-email" name="email" type="email" value="${member.email}" required maxlength="100"></div>
					</div>
					<button class="btn btn-primary">정보 수정</button>
				</form>
				<hr style="border:0;border-top:1px solid var(--line);margin:28px 0 20px">
				<h3 style="font-size:15px">회원 탈퇴</h3>
				<p class="muted" style="font-size:13.5px;margin:6px 0 14px">대출 중인 도서가 있으면 탈퇴할 수 없습니다. 탈퇴 후에는 같은 아이디로 로그인할 수 없습니다.</p>
				<button class="btn btn-danger btn-sm" data-action="withdraw">회원 탈퇴</button>
			</div>`;
		}

		return html`
			<div class="page-title"><h1>내 서재</h1><span class="breadcrumb"><a href="#/">홈</a> › 내 서재</span></div>
			<div class="my-layout">
				<aside class="card profile">
					<div class="avatar">${member.name.slice(0, 1)}</div>
					<h2>${member.name}</h2>
					<p class="id">${member.loginId} · ${member.email}</p>
					<nav class="profile-nav">
						<a href="#/my" class="${tab === "loans" ? "active" : ""}">대출 현황 <span>${active.length}</span></a>
						<a href="#/my?tab=history" class="${tab === "history" ? "active" : ""}">대출 이력 <span>${history.length}</span></a>
						<a href="#/my?tab=profile" class="${tab === "profile" ? "active" : ""}">회원정보 수정 <span>›</span></a>
						<a href="#/" data-action="logout">로그아웃 <span>›</span></a>
					</nav>
				</aside>
				<section>
					${overdue.length ? html`<div class="alert-banner">⚠ 연체 중인 도서가 ${overdue.length}권 있습니다. 반납하기 전까지 새로 대출할 수 없습니다.</div>` : ""}
					<div class="stat-grid">
						<div class="card stat"><small>대출 중</small><strong>${member.activeLoanCount}<em> / ${member.maxLoanCount}권</em></strong></div>
						<div class="card stat"><small>대출 가능</small><strong>${overdue.length ? 0 : member.remainingLoanCount}<em>권</em></strong></div>
						<div class="card stat ${overdue.length ? "alert" : ""}"><small>연체</small><strong>${overdue.length}<em>권</em></strong></div>
					</div>
					<div class="card">${tabs}${body}</div>
					<p class="muted" style="font-size:12.5px;margin-top:12px">대출 기간은 ${policy.periodDays}일이며, 1인 최대 ${policy.maxPerMember}권까지 대출할 수 있습니다.</p>
				</section>
			</div>`;
	}

	// ---------- 페이지: 이용안내 ----------
	async function guidePage() {
		const policy = await loadPolicy();
		return html`
			<div class="page-title"><h1>이용안내</h1><span class="breadcrumb"><a href="#/">홈</a> › 이용안내</span></div>
			<div class="guide-grid">
				<div class="card guide-card"><h3>대출 권수</h3><div class="num">${policy.maxPerMember}<em>권</em></div><p>회원 1인당 동시에 대출할 수 있는 최대 권수입니다.</p></div>
				<div class="card guide-card"><h3>대출 기간</h3><div class="num">${policy.periodDays}<em>일</em></div><p>대출한 날부터 ${policy.periodDays}일 뒤가 반납 예정일입니다.</p></div>
				<div class="card guide-card"><h3>연체</h3><div class="num">대출 정지</div><p>반납 예정일이 지난 도서가 있으면 반납할 때까지 새로 대출할 수 없습니다.</p></div>
			</div>
			<section class="section">
				<div class="section-head"><h2>이용 규정</h2></div>
				<ol class="card rule-list">
					<li><strong>회원가입</strong> 후 바로 대출할 수 있습니다.</li>
					<li>같은 도서라도 <strong>대출 가능 재고</strong>가 남아 있어야 대출할 수 있습니다. 재고는 실시간으로 반영됩니다.</li>
					<li>반납은 <strong>내 서재 › 대출 중</strong>에서 할 수 있습니다.</li>
					<li>서평은 도서마다 <strong>1인 1개</strong>만 작성할 수 있고, 작성자 이름은 일부만 공개됩니다.</li>
					<li>대출 중인 도서가 있으면 <strong>회원 탈퇴</strong>를 할 수 없습니다.</li>
				</ol>
			</section>`;
	}

	// ---------- 페이지: 자료관리 ----------
	function adminPage() {
		return html`
			<div class="page-title"><h1>자료관리</h1><span class="breadcrumb"><a href="#/">홈</a> › 자료관리</span></div>
			<div class="notice-box">관리자 인증이 아직 없어 누구나 이 화면을 사용할 수 있습니다 (데모용). 실제 운영 시 관리자 권한이 필요합니다.</div>
			<div class="admin-grid">
				<section class="card card-pad">
					<h2>외부 API 도서 적재</h2>
					<p class="desc">Kakao 책 검색 결과를 소장 자료로 등록합니다. 페이지당 최대 50권, ISBN-13 이 있는 책만, 이미 있는 ISBN 은 건너뜁니다.</p>
					<form data-form="import">
						<div class="form-row">
							<div class="field"><label for="im-q">검색어</label><input id="im-q" name="query" required placeholder="예: 자바"></div>
							<div class="field"><label for="im-p">페이지 수</label>
								<select id="im-p" name="pages">${[1, 2, 3, 5].map((n) => html`<option value="${n}">${n}페이지 (최대 ${n * 50}권)</option>`)}</select></div>
						</div>
						<button class="btn btn-primary">적재 실행</button>
						<div class="result-box" hidden></div>
					</form>
				</section>
				<section class="card card-pad">
					<h2>도서 직접 등록</h2>
					<p class="desc">ISBN 은 하이픈 없이 13자리 숫자로 입력합니다.</p>
					<form data-form="book">
						<div class="field"><label for="bk-isbn">ISBN</label><input id="bk-isbn" name="isbn" required pattern="\\d{13}" inputmode="numeric" maxlength="13"></div>
						<div class="field"><label for="bk-title">서명</label><input id="bk-title" name="title" required maxlength="500"></div>
						<div class="form-row">
							<div class="field"><label for="bk-author">저자</label><input id="bk-author" name="author" required maxlength="300"></div>
							<div class="field"><label for="bk-pub">발행처</label><input id="bk-pub" name="publisher" maxlength="200"></div>
						</div>
						<div class="form-row">
							<div class="field"><label for="bk-year">발행년도</label><input id="bk-year" name="publishedYear" type="number" min="1000" max="2999"></div>
							<div class="field"><label for="bk-qty">소장 권수</label><input id="bk-qty" name="quantity" type="number" min="1" value="3" required></div>
						</div>
						<button class="btn btn-primary">등록</button>
					</form>
				</section>
			</div>`;
	}

	// ---------- 라우터 ----------
	const routes = [
		{ pattern: /^\/$/, nav: "home", view: () => homePage() },
		{ pattern: /^\/search$/, nav: "search", view: (_, params) => searchPage(params) },
		{ pattern: /^\/book\/(\d+)$/, nav: "search", view: ([id]) => bookPage(id) },
		{ pattern: /^\/login$/, nav: "", view: (_, params) => loginPage(params) },
		{ pattern: /^\/signup$/, nav: "", view: () => signupPage() },
		{ pattern: /^\/my$/, nav: "my", view: (_, params) => myPage(params) },
		{ pattern: /^\/guide$/, nav: "guide", view: () => guidePage() },
		{ pattern: /^\/admin$/, nav: "admin", view: () => adminPage() },
	];

	function navigate(hash, replace = false) {
		if (replace) {
			history.replaceState(null, "", hash);
			route();
		} else if (location.hash === hash) {
			route();
		} else {
			location.hash = hash;
		}
	}

	let routeSeq = 0;
	async function route({ keepScroll = false } = {}) {
		const hash = location.hash.replace(/^#/, "") || "/";
		const [path, search = ""] = hash.split("?");
		const params = new URLSearchParams(search);
		const match = routes.map((r) => ({ r, m: path.match(r.pattern) })).find((x) => x.m);
		const seq = ++routeSeq;

		document.querySelectorAll("[data-nav]").forEach((a) => a.classList.toggle("active", a.dataset.nav === match?.r.nav));
		const headerInput = document.querySelector("#header-search input");
		headerInput.value = path === "/search" ? params.get("q") ?? "" : "";

		if (!match) {
			app.innerHTML = render(html`<div class="card">${emptyView("페이지를 찾을 수 없습니다", raw('<br><a class="btn btn-outline btn-sm" style="margin-top:12px" href="#/">홈으로</a>'))}</div>`);
			return;
		}
		if (!keepScroll) app.innerHTML = render(loadingView());
		try {
			const view = await match.r.view(match.m.slice(1), params);
			if (seq !== routeSeq || view === null) return; // 그 사이 다른 페이지로 이동했거나 리다이렉트됨
			app.innerHTML = render(view);
			document.title = `${pageTitle(match.r.nav, path)} | 오픈SW 도서관`;
		} catch (e) {
			if (seq !== routeSeq) return;
			app.innerHTML = render(errorView(e));
		}
		if (!keepScroll) window.scrollTo(0, 0);
	}

	function pageTitle(nav, path) {
		if (path === "/login") return "로그인";
		if (path === "/signup") return "회원가입";
		if (path.startsWith("/book/")) return app.querySelector("h1")?.textContent ?? "도서 상세";
		return { home: "홈", search: "자료검색", my: "내 서재", guide: "이용안내", admin: "자료관리" }[nav] ?? "";
	}

	function renderAccountNav() {
		const nav = document.getElementById("utility-nav");
		nav.innerHTML = render(state.member
			? html`<span class="who">${state.member.name} 님</span><a href="#/my">내 서재</a><button type="button" data-action="logout">로그아웃</button>`
			: html`<a href="#/login">로그인</a><a href="#/signup">회원가입</a>`);
	}

	// ---------- 이벤트 ----------
	const formData = (form) => Object.fromEntries(new FormData(form).entries());
	const showFormError = (form, message) => {
		const box = form.querySelector(".form-error");
		if (!box) return toast(message, "error");
		box.textContent = message;
		box.hidden = false;
	};

	async function withBusy(button, task) {
		if (button) button.disabled = true;
		try { return await task(); } finally { if (button) button.disabled = false; }
	}

	const formHandlers = {
		async login(form) {
			const data = formData(form);
			const member = await api("POST", "/api/members/login", { loginId: data.loginId.trim(), password: data.password });
			state.member = member;
			store.set(member);
			renderAccountNav();
			toast(`${member.name} 님, 환영합니다.`, "success");
			const next = form.dataset.next;
			navigate(next && next.startsWith("#/") && !next.startsWith("#/login") ? next : "#/");
		},
		async signup(form) {
			const data = formData(form);
			if (data.password !== data.passwordConfirm) throw new ApiError(400, "INVALID_REQUEST", "비밀번호가 일치하지 않습니다.");
			const member = await api("POST", "/api/members", {
				loginId: data.loginId.trim(), password: data.password, name: data.name.trim(), email: data.email.trim(),
			});
			state.member = member;
			store.set(member);
			renderAccountNav();
			toast("회원가입이 완료되었습니다. 바로 대출할 수 있어요.", "success");
			navigate("#/");
		},
		async review(form) {
			const data = formData(form);
			await api("POST", `/api/books/${form.dataset.book}/reviews`, {
				memberId: state.member.id, rating: Number(data.rating), comment: data.comment.trim(),
			});
			toast("서평이 등록되었습니다.", "success");
			route({ keepScroll: true });
		},
		async profile(form) {
			const data = formData(form);
			const member = await api("PUT", `/api/members/${state.member.id}`, { name: data.name.trim(), email: data.email.trim() });
			state.member = member;
			store.set(member);
			renderAccountNav();
			toast("회원정보가 수정되었습니다.", "success");
			route({ keepScroll: true });
		},
		async import(form) {
			const data = formData(form);
			const box = form.querySelector(".result-box");
			box.hidden = true;
			const result = await api("POST", `/api/admin/books/import?${new URLSearchParams({ query: data.query.trim(), pages: data.pages })}`);
			box.textContent = `검색 ${result.fetched}권 중 ${result.inserted}권을 새로 등록했습니다 (이미 소장 ${result.skipped}권).`;
			box.hidden = false;
		},
		async book(form) {
			const data = formData(form);
			const book = await api("POST", "/api/books", {
				isbn: data.isbn.trim(), title: data.title.trim(), author: data.author.trim(),
				publisher: data.publisher.trim() || null,
				publishedYear: data.publishedYear ? Number(data.publishedYear) : null,
				quantity: Number(data.quantity),
			});
			toast(`'${book.title}' 을(를) 등록했습니다.`, "success");
			navigate(`#/book/${book.id}`);
		},
	};

	document.addEventListener("submit", async (event) => {
		const form = event.target;
		if (form.matches("[data-search], #header-search")) {
			event.preventDefault();
			const q = new FormData(form).get("q")?.toString().trim() ?? "";
			const params = new URLSearchParams(location.hash.startsWith("#/search?") ? location.hash.split("?")[1] : "");
			params.delete("page");
			q ? params.set("q", q) : params.delete("q");
			navigate(`#/search${params.toString() ? `?${params}` : ""}`);
			return;
		}
		const handler = formHandlers[form.dataset.form];
		if (!handler) return;
		event.preventDefault();
		form.querySelector(".form-error")?.setAttribute("hidden", "");
		await withBusy(form.querySelector("button:not([type=button])"), async () => {
			try {
				await handler(form);
			} catch (e) {
				showFormError(form, e.message);
			}
		});
	});

	document.addEventListener("click", async (event) => {
		const target = event.target.closest("[data-action], [data-href]");
		if (!target) return;
		if (target.dataset.href) {
			navigate(target.dataset.href);
			return;
		}
		const action = target.dataset.action;
		if (action === "logout") {
			event.preventDefault();
			logout();
		} else if (action === "reload") {
			event.preventDefault();
			route({ keepScroll: true });
		} else if (action === "borrow") {
			const book = app._books?.get(target.dataset.book);
			if (book && await withBusy(target, () => borrow(book))) route({ keepScroll: true });
		} else if (action === "return") {
			const loan = app._loans?.get(target.dataset.loan);
			if (loan && await withBusy(target, () => returnLoan(loan))) route({ keepScroll: true });
		} else if (action === "delete-review") {
			const ok = await confirmDialog({ title: "서평을 삭제하시겠습니까?", body: html`<p>삭제한 서평은 되돌릴 수 없습니다.</p>`, confirmText: "삭제", danger: true });
			if (!ok) return;
			try {
				await api("DELETE", `/api/reviews/${target.dataset.review}?memberId=${state.member.id}`);
				toast("서평을 삭제했습니다.");
				route({ keepScroll: true });
			} catch (e) {
				toast(e.message, "error");
			}
		} else if (action === "withdraw") {
			const ok = await confirmDialog({
				title: "정말 탈퇴하시겠습니까?",
				body: html`<p>탈퇴하면 같은 아이디로 다시 로그인할 수 없습니다.</p>`,
				confirmText: "탈퇴하기", danger: true,
			});
			if (!ok) return;
			try {
				await api("DELETE", `/api/members/${state.member.id}`);
				logout(false);
				toast("회원 탈퇴가 완료되었습니다.");
				navigate("#/");
			} catch (e) {
				toast(e.message, "error");
			}
		}
	});

	document.addEventListener("change", (event) => {
		const target = event.target;
		if (target.matches("[data-sort]")) navigate(target.value);
		if (target.matches("[data-href-on]")) navigate(target.checked ? target.dataset.hrefOn : target.dataset.hrefOff);
	});

	window.addEventListener("hashchange", () => route());

	// ---------- 시작 ----------
	renderAccountNav();
	loadPolicy().then(() => refreshMember());
	route();
})();
