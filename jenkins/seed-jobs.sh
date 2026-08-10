#!/usr/bin/env bash
# 사용법: JENKINS_URL=http://192.168.0.58:8080 JENKINS_AUTH=user:apitoken ./seed-jobs.sh IMS-API HDS_ECM_API ...
set -euo pipefail

: "${JENKINS_URL:?JENKINS_URL 필요}"
: "${JENKINS_AUTH:?JENKINS_AUTH=user:apitoken 필요}"
TEMPLATE="$(dirname "$0")/job-template.xml"

for repo in "$@"; do
  job="${repo}(PR-Guard)"
  xml=$(sed "s/{{REPO_NAME}}/${repo}/g" "$TEMPLATE")
  # 잡이 있으면 갱신, 없으면 생성
  if curl -sf -u "$JENKINS_AUTH" -o /dev/null "$JENKINS_URL/job/$job/api/json"; then
    echo "$xml" | curl -sf -u "$JENKINS_AUTH" -X POST -H 'Content-Type: text/xml' \
      --data-binary @- "$JENKINS_URL/job/$job/config.xml"
    echo "updated: $job"
  else
    echo "$xml" | curl -sf -u "$JENKINS_AUTH" -X POST -H 'Content-Type: text/xml' \
      --data-binary @- "$JENKINS_URL/createItem?name=$job"
    echo "created: $job"
  fi
done
