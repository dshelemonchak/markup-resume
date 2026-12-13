lead='(^|[;&|({`"'"'"']|\$\()[[:space:]]*([A-Za-z_][A-Za-z0-9_]*=[^[:space:]]*[[:space:]]+)*'
options='([[:space:]]+-[^[:space:]]+([[:space:]]+[^-[:space:]][^[:space:]]*)?)*'
git_write="${lead}git${options}[[:space:]]+(commit|push)([[:space:]]|$)"
pr_create="${lead}gh${options}[[:space:]]+pr[[:space:]]+create([[:space:]]|$)"
