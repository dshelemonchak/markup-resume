lead='(^|[;&|({`"'"'"']|\$\()[[:space:]]*([A-Za-z_][A-Za-z0-9_]*=[^[:space:]]*[[:space:]]+)*'
options='([[:space:]]+-[^[:space:]]+([[:space:]]+[^-[:space:]][^[:space:]]*)?)*'
pr_create="${lead}gh${options}[[:space:]]+pr[[:space:]]+create([[:space:]]|$)"

git_subcommand() {
  printf '%s' "${lead}git${options}[[:space:]]+$1([[:space:]]|$)"
}
