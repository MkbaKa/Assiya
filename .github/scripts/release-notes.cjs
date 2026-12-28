const { execFileSync } = require('node:child_process');

function git(...args) {
  return execFileSync('git', args, { encoding: 'utf8' }).trimEnd();
}

// Tags from abandoned drafts and releases on other branches are not boundaries.
async function previousRelease(github, repo, sha) {
  const releases = await github.paginate(github.rest.repos.listReleases, { ...repo, per_page: 100 });
  const published = new Set(releases.filter(r => !r.draft && r.tag_name.startsWith('assiya-v')).map(r => r.tag_name));
  if (!published.size) return;

  const tags = await github.paginate(github.rest.repos.listTags, { ...repo, per_page: 100 });
  const byCommit = new Map(tags.filter(t => published.has(t.name)).map(t => [t.commit.sha, t.name]));
  for (const oid of git('rev-list', '--first-parent', sha).split('\n')) {
    if (oid !== sha && byCommit.has(oid)) return { oid, tag: byCommit.get(oid) };
  }
}

function readCommits(range) {
  const fields = git('log', '--reverse', '--topo-order', '--full-history', '--show-pulls', '-z',
    '--format=%H%x00%P%x00%s%x00%b', range, '--', '.', ':(exclude).*', ':(exclude)assiya-docs/**',
    ':(exclude)*.md').split('\0');
  const commits = [];
  for (let i = 0; i + 3 < fields.length; i += 4) {
    const [oid, parents, subject, body] = fields.slice(i, i + 4);
    commits.push({ oid, merge: parents.includes(' '), subject, body });
  }
  return commits;
}

// Commit.authors includes Co-authored-by trailers and resolves accounts on GitHub.
async function loadContributors(github, repo, commits) {
  for (let i = 0; i < commits.length; i += 25) {
    const batch = commits.slice(i, i + 25);
    const objects = batch.map(({ oid }) => `c${oid}: object(oid: "${oid}") { ...details }`);
    const { repository } = await github.graphql(`
      query($owner: String!, $repo: String!) {
        repository(owner: $owner, name: $repo) { ${objects.join('\n')} }
      }
      fragment details on Commit {
        authors(first: 100) { nodes { name user { login } } }
        associatedPullRequests(first: 10) {
          nodes { number repository { nameWithOwner } }
        }
      }`, repo);
    for (const commit of batch) {
      const details = repository[`c${commit.oid}`];
      if (!details) throw new Error(`Missing GitHub commit metadata for ${commit.oid}`);
      commit.authors = details.authors.nodes;
      commit.pulls = details.associatedPullRequests.nodes;
    }
  }
}

const headings = { feat: '新增', fix: '修复', perf: '性能优化', refactor: '重构', other: '其他变更' };

function classify(subject) {
  const prefix = subject.match(/^([a-z]+(?:\s*[&+,/]\s*[a-z]+)*)(?:\([^)]+\))?!?\s*[:\uFF1A]\s*/i);
  const types = prefix ? prefix[1].toLowerCase().split(/\s*[&+,/]\s*/) : [];
  const category = types.find(type => Object.hasOwn(headings, type));
  if (!category && types.some(type => /^(docs?|tests?|ci|build|chore|style)$/.test(type))) return;

  const title = subject.slice(prefix?.[0].length ?? 0).replace(/^-\s+/, '').trim();
  if (!title || /^(?:initial commit|readme(?:\.md)?|changelog(?:\.md)?|wiki|(?:fix )?typos?)$/i.test(title)) return;
  if (/^(?:(?:bump|release|version)\s+)*(?:assiya-)?v?\d+(?:\.\d+)+(?:[-+][\w.-]+)?$/i.test(title)) return;
  return { category: category ?? 'other', title };
}

function plainText(value) {
  return value.replace(/\S+@\S+/g, '').replace(/[\r\n]+/g, ' ').trim().replace(/[\\`*_\[\]<>]/g, '\\$&');
}

function references(body) {
  const numbers = new Set();
  for (const match of body.matchAll(/(?:^|\s|\()#(\d+)\b/g)) numbers.add(Number(match[1]));
  return numbers;
}

function changes(commits, pulls, repository) {
  const ids = new Set(commits.map(c => c.oid));
  const merged = pulls.filter(p => p.merged_at && ids.has(p.merge_commit_sha));
  const byMerge = new Map(merged.map(p => [p.merge_commit_sha, p]));
  const byNumber = new Map(merged.map(p => [p.number, p]));
  const entries = new Map();
  for (const commit of commits) {
    // A later PR can also contain an earlier PR's merge commit. Its own merge SHA wins.
    const associated = commit.pulls.find(p => byNumber.has(p.number) &&
      p.repository.nameWithOwner.toLowerCase() === repository.toLowerCase());
    const pr = byMerge.get(commit.oid) ?? byNumber.get(associated?.number);
    if (!pr && commit.merge) continue;
    const change = classify(pr?.title ?? commit.subject);
    if (!change) continue;

    const key = pr?.number ?? commit.oid;
    if (!entries.has(key)) {
      const authors = new Set();
      if (pr?.user) authors.add(`@${pr.user.login}`);
      entries.set(key, { ...change, authors, references: pr ? [] : references(commit.body), pr, oid: commit.oid });
    }
    const { authors } = entries.get(key);
    // GitHub attributes a generated merge commit to the person who clicked Merge.
    for (const author of commit.authors.slice(commit.merge ? 1 : 0)) {
      authors.add(author.user ? `@${author.user.login}` : plainText(author.name ?? '') || '未关联账号');
    }
  }
  return [...entries.values()];
}

module.exports = async function generateNotes({ github, repo, sha, serverUrl, version, apVersion }) {
  const previous = await previousRelease(github, repo, sha);
  const commits = readCommits(previous ? `${previous.oid}..${sha}` : sha);
  await loadContributors(github, repo, commits);
  const pulls = await github.paginate(github.rest.pulls.list, { ...repo, state: 'all', per_page: 100 });
  const pullNumbers = new Set(pulls.map(p => p.number));
  const repository = `${repo.owner}/${repo.repo}`;
  const url = `${serverUrl}/${repository}`;
  const entries = changes(commits, pulls, repository);
  const lines = [
    `- \`Assiya-${version}.jar\` 是属性插件本体, 放入服务端的 \`plugins/\` 目录.`,
    `- \`Assiya-AttributePlus-${apVersion}.jar\` 是可选的迁移插件. 需要兼容 AttributePlus 的脚本或 API 时一并安装, 无需安装 AttributePlus 本体.`,
  ];
  for (const [category, heading] of Object.entries(headings)) {
    const group = entries.filter(entry => entry.category === category);
    if (!group.length) continue;
    lines.push('', `## ${heading}`, '');
    for (const { title, authors, references, pr, oid } of group) {
      const link = pr ? `[#${pr.number}](${url}/pull/${pr.number})` : `[${oid.slice(0, 7)}](${url}/commit/${oid})`;
      const refs = [...references].map(n => `[#${n}](${url}/${pullNumbers.has(n) ? 'pull' : 'issues'}/${n})`);
      const source = refs.length ? `${link}, 参考 ${refs.join(', ')}` : link;
      lines.push(`- ${plainText(title)} · ${[...authors].join(', ') || '未关联账号'} · ${source}`);
    }
  }
  if (previous) {
    lines.push('', `[Full Changelog](${url}/compare/${previous.tag}...assiya-v${version})`);
  }
  return lines.join('\n') + '\n';
};
